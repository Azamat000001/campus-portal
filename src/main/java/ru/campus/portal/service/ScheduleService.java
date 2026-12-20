package ru.campus.portal.service;

import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.CalendarEvent;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.repository.ScheduleRepository;

@Service
public class ScheduleService {
    private final ScheduleRepository schedules;
    private final AuditService audit;
    private final NotificationService notifications;
    public ScheduleService(ScheduleRepository schedules,AuditService audit,NotificationService notifications){this.schedules=schedules;this.audit=audit;this.notifications=notifications;}


    public List<CalendarEvent> week(PortalUserDetails user, LocalDate from, String requestedGroup) {
        LocalDate start = from.with(java.time.DayOfWeek.MONDAY);
        String group = requestedGroup == null || requestedGroup.isBlank() ? null : requestedGroup;
        return schedules.week(start, user.role(), user.personId(), group);
    }

    @Transactional
    public long create(PatternRequest req, PortalUserDetails actor) {
        lockSchedule();
        req = resolve(req);
        validate(req);
        if (!schedules.groupExists(req.groupName())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Неизвестная учебная группа");
        if (!schedules.courseExists(req.courseId())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Курс не найден");
        Long id = schedules.insertPattern(req.courseId(),req.dayOfWeek(),req.startsAt(),req.endsAt(),req.room().trim(),req.groupName(),req.offeringId());
        checkConflicts(id, req.dayOfWeek(), null);
        audit.record(actor,"SCHEDULE_CREATED","SCHEDULE",id,null,req);
        notifyStudents(req.offeringId(),req.courseId(),req.groupName(),"SCHEDULE_CHANGED","Добавлено занятие","В расписание добавлено еженедельное занятие.","/schedule","SCHEDULE",id,actor.id());
        return id;
    }

    @Transactional
    public void update(long id, PatternRequest req, PortalUserDetails actor) {
        lockSchedule();
        Map<String,Object> old = pattern(id);
        req = resolve(req);
        if (!Objects.equals(old.get("offering_id"),req.offeringId()))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Создайте отдельный шаблон для другого проведения");
        if (schedules.hasHistory(id))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Нельзя изменить шаблон с историей занятий");
        validate(req);
        if (!schedules.groupExists(req.groupName())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Неизвестная учебная группа");
        if (!schedules.courseExists(req.courseId())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Курс не найден");
        schedules.updatePattern(id,req.courseId(),req.dayOfWeek(),req.startsAt(),req.endsAt(),req.room().trim(),req.groupName());
        checkConflicts(id, req.dayOfWeek(), null);
        audit.record(actor,"SCHEDULE_UPDATED","SCHEDULE",id,old,req);
        notifyStudents(req.offeringId(),req.courseId(),req.groupName(),"SCHEDULE_CHANGED","Расписание изменено","Проверь обновлённое расписание.","/schedule","SCHEDULE",id,actor.id());
    }

    @Transactional
    public void delete(long id, PortalUserDetails actor) {
        lockSchedule();
        Map<String,Object> old = pattern(id);
        long course = ((Number)old.get("course_id")).longValue();
        String group = (String)old.get("group_name");
        notifyStudents((Long)old.get("offering_id"),course,group,"SCHEDULE_CHANGED","Занятие удалено","Занятие исключено из расписания.","/schedule","SCHEDULE",id,actor.id());
        schedules.deactivate(id);
        audit.record(actor,"SCHEDULE_DEACTIVATED","SCHEDULE",id,old,Map.of("active",false));
    }

    @Transactional
    public void override(long id, OverrideRequest req, PortalUserDetails actor) {
        lockSchedule();
        Map<String,Object> pattern = pattern(id);
        if (req.classDate()==null || req.status()==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Укажите дату и статус занятия");
        LocalDate actual = req.targetDate()==null ? req.classDate() : req.targetDate();
        validateTransfer(req);
        if (!withinTerm(pattern,actual) || !withinTerm(pattern,req.classDate()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Дата вне семестра");
        if (schedules.hasAttendance(id,req.classDate()))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Посещаемость занятия уже отмечена");
        if (req.classDate().getDayOfWeek().getValue()!=((Number)pattern.get("day_of_week")).intValue())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Дата должна совпадать с днём недели занятия");
        if (!List.of("CANCELLED","MOVED").contains(req.status()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Статус должен быть CANCELLED или MOVED");
        if ("MOVED".equals(req.status()) && (req.startsAt()==null || req.endsAt()==null || !req.startsAt().isBefore(req.endsAt())))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Для переноса укажите корректные время начала и окончания");
        if (req.room()!=null && req.room().trim().length()>40)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Слишком длинный номер аудитории");
        String room = req.room()==null || req.room().isBlank() ? null : req.room().trim();
        List<Map<String,Object>> existing = schedules.overrides(id,req.classDate());
        schedules.saveOverride(id,req.classDate(),req.status(),req.startsAt(),req.endsAt(),room,
                req.reason()==null?"":req.reason().trim(),actor.id(),req.targetDate(),req.substituteTeacherId());
        if ("MOVED".equals(req.status())) checkEffective(id,actual);
        Map<String,Object> after = Map.of("targetDate",actual,"substituteTeacherId",Objects.toString(req.substituteTeacherId(),""),"status",req.status(),"startsAt",Objects.toString(req.startsAt(),""),"endsAt",Objects.toString(req.endsAt(),""),"room",Objects.toString(req.room(),""),"reason",Objects.toString(req.reason(),""));
        long course = ((Number)pattern.get("course_id")).longValue();
        notifyStudents((Long)pattern.get("offering_id"),course,(String)pattern.get("group_name"),"SCHEDULE_CHANGED","Изменение занятия",req.status().equals("CANCELLED")?"Занятие отменено на "+req.classDate()+".":"Занятие перенесено на "+actual+".","/schedule","SCHEDULE",id,actor.id());
        audit.record(actor,existing.isEmpty()?"SCHEDULE_EXCEPTION_CREATED":"SCHEDULE_EXCEPTION_UPDATED","SCHEDULE_OVERRIDE",id,existing.isEmpty()?null:existing.get(0),after);
    }

    private Map<String,Object> pattern(long id) {
        var rows = schedules.patternForUpdate(id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Занятие не найдено");
        return rows.get(0);
    }

    private void notifyStudents(Long offering,long course,String group,String type,String title,String text,
                                String link,String related,Long id,Long actor) {
        if (offering == null) notifications.forCourseStudents(course,group,type,title,text,link,related,id,actor);
        else for (long student : schedules.offeringStudents(offering))
            notifications.forStudent(student,type,title,text,link,related,id,actor);
    }

    static boolean withinTerm(Map<String,Object> row,LocalDate date) {
        return row.get("offering_id")==null || (!date.isBefore(((Date)row.get("starts_on")).toLocalDate())
                && !date.isAfter(((Date)row.get("ends_on")).toLocalDate()));
    }

    private PatternRequest resolve(PatternRequest req) {
        if (req.offeringId()==null) return req;
        var rows = schedules.resolveOffering(req.offeringId(),req.dayOfWeek());
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Проведение или день семестра не найден");
        var row=rows.get(0);
        return new PatternRequest((Long)row.get("course_id"),(String)row.get("group_name"),req.dayOfWeek(),
                req.startsAt(),req.endsAt(),req.room(),req.offeringId());
    }
    private void validate(PatternRequest r){if(r.courseId()<=0||r.dayOfWeek()<1||r.dayOfWeek()>7||r.startsAt()==null||r.endsAt()==null||!r.startsAt().isBefore(r.endsAt())||r.room()==null||r.room().isBlank()||r.room().trim().length()>40||r.groupName()==null||r.groupName().isBlank())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Проверьте курс, группу, день, время и аудиторию");}
    void validateTeacherChange(long courseId) {
        for (var pattern : schedules.legacyPatternsForCourse(courseId))
            checkConflicts(pattern.id(),pattern.weekday(),null);
    }

    void lockSchedule() {
        // Serialize administrative writes, including the empty timetable case.
        schedules.lockWrites();
    }

    record Slot(long id, long teacher, String group, String room, LocalTime start, LocalTime end,LocalDate first,LocalDate last) {
        Slot(long id,long teacher,String group,String room,LocalTime start,LocalTime end) {
            this(id,teacher,group,room,start,end,LocalDate.MIN,LocalDate.MAX);
        }
        boolean includes(LocalDate date) {return !date.isBefore(first) && !date.isAfter(last);}
        boolean conflicts(Slot other) {
            return !last.isBefore(other.first) && !first.isAfter(other.last) && id != other.id && start.isBefore(other.end) && other.start.isBefore(end)
                    && (teacher == other.teacher || group == null || other.group == null
                        || group.equals(other.group) || room.trim().equalsIgnoreCase(other.room.trim()));
        }
    }

    record Change(long id, LocalDate day, boolean cancelled, String room, LocalTime start, LocalTime end) {
        Slot apply(Slot base) {
            if (cancelled) return null;
            return new Slot(id, base.teacher, base.group, room == null ? base.room : room, start, end,base.first,base.last);
        }
    }

    private void checkConflicts(long id, int weekday, LocalDate singleDate) {
        List<Slot> slots = schedules.slots(weekday).stream()
                .map(s -> new Slot(s.id(),s.teacher(),s.group(),s.room(),s.start(),s.end(),s.first(),s.last())).toList();
        verifySlots(id, slots, List.of(), singleDate);
        checkEffective(id,null);
    }

    private void checkEffective(long id, LocalDate actual) {
        if (schedules.effectiveConflict(id,actual))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Конфликт даты, группы, аудитории или преподавателя");
    }

    static void validateTransfer(OverrideRequest req) {
        if (("CANCELLED".equals(req.status()) && (req.targetDate()!=null || req.substituteTeacherId()!=null))
                || (req.substituteTeacherId()!=null && req.substituteTeacherId()<=0)
                || (req.reason()!=null && req.reason().length()>500))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Проверьте дату, замену и причину");
    }

    static void verifySlots(long id, List<Slot> slots, List<Change> changes, LocalDate singleDate) {
        Slot target = slots.stream().filter(s -> s.id == id).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,"Занятие неактивно"));
        Map<LocalDate,Map<Long,Change>> byDate = new HashMap<>();
        // A null date represents an ordinary week with no exceptions.
        byDate.put(singleDate,new HashMap<>());
        for (Change change : changes)
            byDate.computeIfAbsent(change.day,k -> new HashMap<>()).put(change.id,change);
        for (var day : byDate.keySet()) {
            if (day!=null && !target.includes(day)) continue;
            var overrides=byDate.get(day);
            Slot requested = overrides.containsKey(id) ? overrides.get(id).apply(target) : target;
            if (requested == null) continue;
            for (Slot pattern : slots) {
                if (day!=null && !pattern.includes(day)) continue;
                Slot other = overrides.containsKey(pattern.id) ? overrides.get(pattern.id).apply(pattern) : pattern;
                if (other != null && requested.conflicts(other))
                    throw new ResponseStatusException(HttpStatus.CONFLICT,"В это время заняты группа, преподаватель или аудитория");
            }
        }
    }
    public record PatternRequest(long courseId,String groupName,int dayOfWeek,LocalTime startsAt,LocalTime endsAt,String room,Long offeringId){
        public PatternRequest(long c,String g,int d,LocalTime a,LocalTime b,String r){this(c,g,d,a,b,r,null);}
    }
    public record OverrideRequest(LocalDate classDate,String status,LocalTime startsAt,LocalTime endsAt,String room,String reason,LocalDate targetDate,Long substituteTeacherId){}
}
