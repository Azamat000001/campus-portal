package ru.campus.portal.service;

import java.sql.Date;
import java.sql.Time;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.CalendarEvent;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class ScheduleService {
    private final JdbcTemplate db;
    private final AuditService audit;
    private final NotificationService notifications;
    public ScheduleService(JdbcTemplate db,AuditService audit,NotificationService notifications){this.db=db;this.audit=audit;this.notifications=notifications;}

    public List<CalendarEvent> week(PortalUserDetails user,LocalDate from,String requestedGroup){
        LocalDate start=from.with(java.time.DayOfWeek.MONDAY),end=start.plusDays(6);
        List<Map<String,Object>> patterns;
        if("STUDENT".equals(user.role())) patterns=db.queryForList("SELECT DISTINCT s.id AS schedule_id,c.id AS course_id,c.title AS course,t.full_name AS teacher,s.group_name,s.day_of_week,s.starts_at,s.ends_at,s.room FROM schedule s JOIN courses c ON c.id=s.course_id LEFT JOIN teachers t ON t.id=c.teacher_id JOIN enrollments e ON e.course_id=c.id JOIN students st ON st.id=e.student_id WHERE st.id=? AND s.active AND c.active AND (s.group_name IS NULL OR s.group_name=st.group_name) ORDER BY s.day_of_week,s.starts_at",user.personId());
        else if("TEACHER".equals(user.role())) patterns=db.queryForList("SELECT s.id AS schedule_id,c.id AS course_id,c.title AS course,t.full_name AS teacher,s.group_name,s.day_of_week,s.starts_at,s.ends_at,s.room FROM schedule s JOIN courses c ON c.id=s.course_id LEFT JOIN teachers t ON t.id=c.teacher_id WHERE c.teacher_id=? AND s.active AND c.active ORDER BY s.day_of_week,s.starts_at",user.personId());
        else if(requestedGroup==null||requestedGroup.isBlank()) patterns=db.queryForList("SELECT s.id AS schedule_id,c.id AS course_id,c.title AS course,t.full_name AS teacher,s.group_name,s.day_of_week,s.starts_at,s.ends_at,s.room FROM schedule s JOIN courses c ON c.id=s.course_id LEFT JOIN teachers t ON t.id=c.teacher_id WHERE s.active AND c.active ORDER BY s.day_of_week,s.starts_at");
        else patterns=db.queryForList("SELECT s.id AS schedule_id,c.id AS course_id,c.title AS course,t.full_name AS teacher,s.group_name,s.day_of_week,s.starts_at,s.ends_at,s.room FROM schedule s JOIN courses c ON c.id=s.course_id LEFT JOIN teachers t ON t.id=c.teacher_id WHERE s.group_name=? AND s.active AND c.active ORDER BY s.day_of_week,s.starts_at",requestedGroup);
        List<Map<String,Object>> changes=db.queryForList("SELECT schedule_id,class_date,status,starts_at,ends_at,room,reason FROM schedule_overrides WHERE class_date BETWEEN ? AND ?",Date.valueOf(start),Date.valueOf(end));
        Map<String,Map<String,Object>> changeMap=new HashMap<>();
        for(Map<String,Object> c:changes) changeMap.put(c.get("schedule_id")+"/"+c.get("class_date"),c);
        List<CalendarEvent> events=new ArrayList<>();
        for(Map<String,Object> p:patterns){
            long scheduleId=((Number)p.get("schedule_id")).longValue();int dow=((Number)p.get("day_of_week")).intValue();
            for(LocalDate day=start;!day.isAfter(end);day=day.plusDays(1)) if(day.getDayOfWeek().getValue()==dow){
                Map<String,Object> change=changeMap.get(scheduleId+"/"+Date.valueOf(day));
                String status=change==null?"SCHEDULED":String.valueOf(change.get("status"));
                Time starts=(Time)(change!=null&&change.get("starts_at")!=null?change.get("starts_at"):p.get("starts_at"));
                Time ends=(Time)(change!=null&&change.get("ends_at")!=null?change.get("ends_at"):p.get("ends_at"));
                String room=change!=null&&change.get("room")!=null?String.valueOf(change.get("room")):String.valueOf(p.get("room"));
                events.add(new CalendarEvent(scheduleId,((Number)p.get("course_id")).longValue(),String.valueOf(p.get("course")),String.valueOf(p.get("teacher")),(String)p.get("group_name"),dow,day,starts.toLocalTime(),ends.toLocalTime(),room,status,change==null?"":String.valueOf(change.get("reason"))));
            }
        }
        events.sort(Comparator.comparing(CalendarEvent::date).thenComparing(CalendarEvent::startsAt));return events;
    }

    @Transactional public long create(PatternRequest req,PortalUserDetails actor){
        lockSchedule();
        validate(req);if(!groupExists(req.groupName()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Неизвестная учебная группа");
        if(!courseExists(req.courseId()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Курс не найден");
        Long id=db.queryForObject("INSERT INTO schedule(course_id,day_of_week,starts_at,ends_at,room,group_name) VALUES (?,?,?,?,?,?) RETURNING id",Long.class,req.courseId(),req.dayOfWeek(),Time.valueOf(req.startsAt()),Time.valueOf(req.endsAt()),req.room().trim(),req.groupName());
        checkConflicts(id, req.dayOfWeek(), null);
        audit.record(actor,"SCHEDULE_CREATED","SCHEDULE",id,null,req);
        notifications.forCourseStudents(req.courseId(),req.groupName(),"SCHEDULE_CHANGED","Добавлено занятие","В расписание добавлено еженедельное занятие.","/schedule","SCHEDULE",id,actor.id());
        return id;
    }
    @Transactional public void update(long id,PatternRequest req,PortalUserDetails actor){
        lockSchedule();
        Map<String,Object> old=pattern(id);validate(req);if(!groupExists(req.groupName()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Неизвестная учебная группа");if (!courseExists(req.courseId())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Курс не найден");
        db.update("UPDATE schedule SET course_id=?,day_of_week=?,starts_at=?,ends_at=?,room=?,group_name=? WHERE id=?",req.courseId(),req.dayOfWeek(),Time.valueOf(req.startsAt()),Time.valueOf(req.endsAt()),req.room().trim(),req.groupName(),id);
        checkConflicts(id, req.dayOfWeek(), null);
        audit.record(actor,"SCHEDULE_UPDATED","SCHEDULE",id,old,req);
        notifications.forCourseStudents(req.courseId(),req.groupName(),"SCHEDULE_CHANGED","Расписание изменено","Проверь обновлённое расписание.","/schedule","SCHEDULE",id,actor.id());
    }
    @Transactional public void delete(long id,PortalUserDetails actor){Map<String,Object> old=pattern(id);long course=((Number)old.get("course_id")).longValue();String group=(String)old.get("group_name");notifications.forCourseStudents(course,group,"SCHEDULE_CHANGED","Занятие удалено","Занятие исключено из расписания.","/schedule","SCHEDULE",id,actor.id());db.update("UPDATE schedule SET active=FALSE WHERE id=?",id);audit.record(actor,"SCHEDULE_DEACTIVATED","SCHEDULE",id,old,Map.of("active",false));}
    @Transactional public void override(long id,OverrideRequest req,PortalUserDetails actor){
        lockSchedule();
        Map<String,Object> pattern=pattern(id);if(req.classDate()==null||req.status()==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Укажите дату и статус занятия");
        if(req.classDate().getDayOfWeek().getValue()!=((Number)pattern.get("day_of_week")).intValue())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Дата должна совпадать с днём недели занятия");
        if(!List.of("CANCELLED","MOVED").contains(req.status()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Статус должен быть CANCELLED или MOVED");
        if("MOVED".equals(req.status())&&(req.startsAt()==null||req.endsAt()==null||!req.startsAt().isBefore(req.endsAt())))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Для переноса укажите корректные время начала и окончания");
        if (req.room()!=null && req.room().trim().length()>40)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Слишком длинный номер аудитории");
        String room = req.room()==null || req.room().isBlank() ? null : req.room().trim();
        List<Map<String,Object>> existing=db.queryForList("SELECT status,starts_at,ends_at,room,reason FROM schedule_overrides WHERE schedule_id=? AND class_date=?",id,req.classDate());
        db.update("INSERT INTO schedule_overrides(schedule_id,class_date,status,starts_at,ends_at,room,reason,created_by) VALUES (?,?,?,?,?,?,?,?) ON CONFLICT(schedule_id,class_date) DO UPDATE SET status=EXCLUDED.status,starts_at=EXCLUDED.starts_at,ends_at=EXCLUDED.ends_at,room=EXCLUDED.room,reason=EXCLUDED.reason,created_by=EXCLUDED.created_by,created_at=CURRENT_TIMESTAMP",id,req.classDate(),req.status(),req.startsAt()==null?null:Time.valueOf(req.startsAt()),req.endsAt()==null?null:Time.valueOf(req.endsAt()),room,req.reason()==null?"":req.reason().trim(),actor.id());
        if ("MOVED".equals(req.status())) checkConflicts(id, req.classDate().getDayOfWeek().getValue(), req.classDate());
        Map<String,Object> after=Map.of("status",req.status(),"startsAt",Objects.toString(req.startsAt(),""),"endsAt",Objects.toString(req.endsAt(),""),"room",Objects.toString(req.room(),""),"reason",Objects.toString(req.reason(),""));
        long course=((Number)pattern.get("course_id")).longValue();notifications.forCourseStudents(course,(String)pattern.get("group_name"),"SCHEDULE_CHANGED","Изменение занятия",req.status().equals("CANCELLED")?"Занятие отменено на "+req.classDate()+".":"Занятие перенесено на "+req.classDate()+".","/schedule","SCHEDULE",id,actor.id());
        audit.record(actor,existing.isEmpty()?"SCHEDULE_EXCEPTION_CREATED":"SCHEDULE_EXCEPTION_UPDATED","SCHEDULE_OVERRIDE",id,existing.isEmpty()?null:existing.get(0),after);
    }
    private Map<String,Object> pattern(long id){List<Map<String,Object>> rows=db.queryForList("SELECT s.*,c.title AS course FROM schedule s JOIN courses c ON c.id=s.course_id WHERE s.id=? AND s.active",id);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Занятие не найдено");return rows.get(0);}
    private void validate(PatternRequest r){if(r.courseId()<=0||r.dayOfWeek()<1||r.dayOfWeek()>7||r.startsAt()==null||r.endsAt()==null||!r.startsAt().isBefore(r.endsAt())||r.room()==null||r.room().isBlank()||r.room().trim().length()>40||r.groupName()==null||r.groupName().isBlank())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Проверьте курс, группу, день, время и аудиторию");}
    private boolean groupExists(String group){Integer n=db.queryForObject("SELECT count(*) FROM student_groups WHERE group_name=? AND active",Integer.class,group);return n!=null&&n>0;}
    private boolean courseExists(long id){Integer n=db.queryForObject("SELECT count(*) FROM courses WHERE id=? AND active",Integer.class,id);return n!=null&&n>0;}
    void validateTeacherChange(long courseId) {
        db.query("SELECT id,day_of_week FROM schedule WHERE active AND course_id=?",
            (org.springframework.jdbc.core.RowCallbackHandler) rs ->
                checkConflicts(rs.getLong(1), rs.getInt(2), null), courseId);
    }

    void lockSchedule() {
        // Serialize infrequent administrative writes, including the empty timetable case.
        db.execute("LOCK TABLE schedule, schedule_overrides IN SHARE ROW EXCLUSIVE MODE");
    }

    record Slot(long id, long teacher, String group, String room, LocalTime start, LocalTime end) {
        boolean conflicts(Slot other) {
            return id != other.id && start.isBefore(other.end) && other.start.isBefore(end)
                    && (teacher == other.teacher || group == null || other.group == null
                        || group.equals(other.group) || room.trim().equalsIgnoreCase(other.room.trim()));
        }
    }

    record Change(long id, LocalDate day, boolean cancelled, String room, LocalTime start, LocalTime end) {
        Slot apply(Slot base) {
            if (cancelled) return null;
            return new Slot(id, base.teacher, base.group, room == null ? base.room : room, start, end);
        }
    }

    private void checkConflicts(long id, int weekday, LocalDate singleDate) {
        List<Slot> slots = db.query("""
            SELECT s.id,c.teacher_id,s.group_name,s.room,s.starts_at,s.ends_at
            FROM schedule s JOIN courses c ON c.id=s.course_id
            WHERE s.active AND c.active AND s.day_of_week=?
            """, (rs,n) -> new Slot(rs.getLong(1),rs.getLong(2),rs.getString(3),rs.getString(4),
                    rs.getObject(5,LocalTime.class),rs.getObject(6,LocalTime.class)), weekday);
        List<Change> changes = db.query("""
            SELECT o.schedule_id,o.class_date,o.status,o.room,o.starts_at,o.ends_at
            FROM schedule_overrides o JOIN schedule s ON s.id=o.schedule_id
            WHERE s.active AND s.day_of_week=? AND extract(isodow FROM o.class_date)=s.day_of_week
              AND (CAST(? AS date) IS NULL OR o.class_date=?)
            """, (rs,n) -> new Change(rs.getLong(1),rs.getObject(2,LocalDate.class),
                    "CANCELLED".equals(rs.getString(3)),rs.getString(4),
                    rs.getObject(5,LocalTime.class),rs.getObject(6,LocalTime.class)), weekday,singleDate,singleDate);
        verifySlots(id, slots, changes, singleDate);
    }

    static void verifySlots(long id, List<Slot> slots, List<Change> changes, LocalDate singleDate) {
        Slot target = slots.stream().filter(s -> s.id == id).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,"Занятие неактивно"));
        Map<LocalDate,Map<Long,Change>> byDate = new HashMap<>();
        // A null date represents an ordinary week with no exceptions.
        byDate.put(singleDate,new HashMap<>());
        for (Change change : changes)
            byDate.computeIfAbsent(change.day,k -> new HashMap<>()).put(change.id,change);
        for (var overrides : byDate.values()) {
            Slot requested = overrides.containsKey(id) ? overrides.get(id).apply(target) : target;
            if (requested == null) continue;
            for (Slot pattern : slots) {
                Slot other = overrides.containsKey(pattern.id) ? overrides.get(pattern.id).apply(pattern) : pattern;
                if (other != null && requested.conflicts(other))
                    throw new ResponseStatusException(HttpStatus.CONFLICT,"В это время заняты группа, преподаватель или аудитория");
            }
        }
    }
    public record PatternRequest(long courseId,String groupName,int dayOfWeek,LocalTime startsAt,LocalTime endsAt,String room){}
    public record OverrideRequest(LocalDate classDate,String status,LocalTime startsAt,LocalTime endsAt,String room,String reason){}
}
