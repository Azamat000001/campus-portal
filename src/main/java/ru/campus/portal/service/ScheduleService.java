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
        LocalDate start=from.with(java.time.DayOfWeek.MONDAY);
        return db.query("""
            WITH days AS (SELECT CAST(? AS date)+i AS actual FROM generate_series(0,6) i),
            """ + OCCURRENCES + """
            SELECT e.*,t.full_name AS teacher FROM events e LEFT JOIN teachers t ON t.id=e.teacher_id
            WHERE (?='ADMIN' AND (CAST(? AS text) IS NULL OR e.group_name=?))
                OR (?='TEACHER' AND e.teacher_id=?)
                OR (?='STUDENT' AND (
                    EXISTS (SELECT FROM offering_enrollments oe WHERE oe.offering_id=e.offering_id AND oe.student_id=?)
                    OR (e.offering_id IS NULL AND EXISTS (
                        SELECT FROM enrollments en JOIN students st ON st.id=en.student_id
                        WHERE en.course_id=e.course_id AND st.id=? AND (e.group_name IS NULL OR st.group_name=e.group_name)))
                ))
            ORDER BY e.actual,e.starts_at,e.id
            """,(rs,i)->new CalendarEvent(rs.getLong("id"),rs.getLong("course_id"),rs.getString("title"),
            rs.getString("teacher"),rs.getString("group_name"),rs.getDate("actual").toLocalDate().getDayOfWeek().getValue(),
            rs.getDate("actual").toLocalDate(),rs.getTime("starts_at").toLocalTime(),rs.getTime("ends_at").toLocalTime(),
            rs.getString("room"),rs.getString("status"),rs.getString("reason"),(Long)rs.getObject("offering_id"),
            (Long)rs.getObject("semester_id"),rs.getDate("original").toLocalDate(),(Long)rs.getObject("substitute_teacher_id")),
            start,user.role(),requestedGroup==null||requestedGroup.isBlank()?null:requestedGroup,requestedGroup,
            user.role(),user.personId(),user.role(),user.personId(),user.personId());
    }

    // A moved occurrence replaces its original, even across calendar weeks.
    private static final String OCCURRENCES = """
        instances AS (
            SELECT d.actual,s.id,d.actual AS original FROM days d
            JOIN schedule s ON s.day_of_week=extract(isodow FROM d.actual)
            WHERE NOT EXISTS (SELECT FROM schedule_overrides x WHERE x.schedule_id=s.id AND x.class_date=d.actual)
            UNION ALL
            SELECT d.actual,x.schedule_id,x.class_date FROM days d
            JOIN schedule_overrides x ON COALESCE(x.target_date,x.class_date)=d.actual
        ), events AS (
            SELECT i.actual,i.original,s.id,s.course_id,c.title,s.group_name,s.offering_id,o.semester_id,
                COALESCE(x.substitute_teacher_id,o.teacher_id,c.teacher_id) AS teacher_id,x.substitute_teacher_id,
                COALESCE(x.starts_at,s.starts_at) AS starts_at,COALESCE(x.ends_at,s.ends_at) AS ends_at,
                COALESCE(x.room,s.room) AS room,COALESCE(x.status,'SCHEDULED') AS status,COALESCE(x.reason,'') AS reason
            FROM instances i JOIN schedule s ON s.id=i.id JOIN courses c ON c.id=s.course_id
            LEFT JOIN course_offerings o ON o.id=s.offering_id LEFT JOIN semesters m ON m.id=o.semester_id
            LEFT JOIN schedule_overrides x ON x.schedule_id=s.id AND x.class_date=i.original
            WHERE s.active AND c.active AND (m.id IS NULL OR i.actual BETWEEN m.starts_on AND m.ends_on)
        )
        """;

    @Transactional public long create(PatternRequest req,PortalUserDetails actor){
        lockSchedule();
        req=resolve(req);
        validate(req);if(!groupExists(req.groupName()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Неизвестная учебная группа");
        if(!courseExists(req.courseId()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Курс не найден");
        Long id=db.queryForObject("INSERT INTO schedule(course_id,day_of_week,starts_at,ends_at,room,group_name,offering_id) VALUES (?,?,?,?,?,?,?) RETURNING id",Long.class,req.courseId(),req.dayOfWeek(),Time.valueOf(req.startsAt()),Time.valueOf(req.endsAt()),req.room().trim(),req.groupName(),req.offeringId());
        checkConflicts(id, req.dayOfWeek(), null);
        audit.record(actor,"SCHEDULE_CREATED","SCHEDULE",id,null,req);
        notifyStudents(req.offeringId(),req.courseId(),req.groupName(),"SCHEDULE_CHANGED","Добавлено занятие","В расписание добавлено еженедельное занятие.","/schedule","SCHEDULE",id,actor.id());
        return id;
    }
    @Transactional public void update(long id,PatternRequest req,PortalUserDetails actor){
        lockSchedule();
        Map<String,Object> old=pattern(id);
        req=resolve(req);
        if (!Objects.equals(old.get("offering_id"),req.offeringId()))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Создайте отдельный шаблон для другого проведения");
        if (Boolean.TRUE.equals(db.queryForObject("""
            SELECT EXISTS(SELECT FROM lesson_sessions WHERE schedule_id=? UNION ALL
                          SELECT FROM attendance WHERE schedule_id=? UNION ALL
                          SELECT FROM schedule_overrides WHERE schedule_id=?)
            """,Boolean.class,id,id,id)))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Нельзя изменить шаблон с историей занятий");
        validate(req);if(!groupExists(req.groupName()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Неизвестная учебная группа");if (!courseExists(req.courseId())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Курс не найден");
        db.update("UPDATE schedule SET course_id=?,day_of_week=?,starts_at=?,ends_at=?,room=?,group_name=? WHERE id=?",req.courseId(),req.dayOfWeek(),Time.valueOf(req.startsAt()),Time.valueOf(req.endsAt()),req.room().trim(),req.groupName(),id);
        checkConflicts(id, req.dayOfWeek(), null);
        audit.record(actor,"SCHEDULE_UPDATED","SCHEDULE",id,old,req);
        notifyStudents(req.offeringId(),req.courseId(),req.groupName(),"SCHEDULE_CHANGED","Расписание изменено","Проверь обновлённое расписание.","/schedule","SCHEDULE",id,actor.id());
    }
    @Transactional public void delete(long id,PortalUserDetails actor){lockSchedule();Map<String,Object> old=pattern(id);long course=((Number)old.get("course_id")).longValue();String group=(String)old.get("group_name");notifyStudents((Long)old.get("offering_id"),course,group,"SCHEDULE_CHANGED","Занятие удалено","Занятие исключено из расписания.","/schedule","SCHEDULE",id,actor.id());db.update("UPDATE schedule SET active=FALSE WHERE id=?",id);audit.record(actor,"SCHEDULE_DEACTIVATED","SCHEDULE",id,old,Map.of("active",false));}
    @Transactional public void override(long id,OverrideRequest req,PortalUserDetails actor){
        lockSchedule();
        Map<String,Object> pattern=pattern(id);if(req.classDate()==null||req.status()==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Укажите дату и статус занятия");
        LocalDate actual=req.targetDate()==null?req.classDate():req.targetDate();
        validateTransfer(req);
        if (!withinTerm(pattern,actual) || !withinTerm(pattern,req.classDate()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Дата вне семестра");
        if (Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT FROM attendance WHERE schedule_id=? AND class_date=?)",Boolean.class,id,req.classDate())))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Посещаемость занятия уже отмечена");
        if(req.classDate().getDayOfWeek().getValue()!=((Number)pattern.get("day_of_week")).intValue())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Дата должна совпадать с днём недели занятия");
        if(!List.of("CANCELLED","MOVED").contains(req.status()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Статус должен быть CANCELLED или MOVED");
        if("MOVED".equals(req.status())&&(req.startsAt()==null||req.endsAt()==null||!req.startsAt().isBefore(req.endsAt())))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Для переноса укажите корректные время начала и окончания");
        if (req.room()!=null && req.room().trim().length()>40)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Слишком длинный номер аудитории");
        String room = req.room()==null || req.room().isBlank() ? null : req.room().trim();
        List<Map<String,Object>> existing=db.queryForList("SELECT status,starts_at,ends_at,room,reason,target_date,substitute_teacher_id FROM schedule_overrides WHERE schedule_id=? AND class_date=?",id,req.classDate());
        db.update("INSERT INTO schedule_overrides(schedule_id,class_date,status,starts_at,ends_at,room,reason,created_by,target_date,substitute_teacher_id) VALUES (?,?,?,?,?,?,?,?,?,?) ON CONFLICT(schedule_id,class_date) DO UPDATE SET target_date=EXCLUDED.target_date,substitute_teacher_id=EXCLUDED.substitute_teacher_id,status=EXCLUDED.status,starts_at=EXCLUDED.starts_at,ends_at=EXCLUDED.ends_at,room=EXCLUDED.room,reason=EXCLUDED.reason,created_by=EXCLUDED.created_by,created_at=CURRENT_TIMESTAMP",id,req.classDate(),req.status(),req.startsAt()==null?null:Time.valueOf(req.startsAt()),req.endsAt()==null?null:Time.valueOf(req.endsAt()),room,req.reason()==null?"":req.reason().trim(),actor.id(),req.targetDate(),req.substituteTeacherId());
        if ("MOVED".equals(req.status())) checkEffective(id,actual);
        Map<String,Object> after=Map.of("targetDate",actual,"substituteTeacherId",Objects.toString(req.substituteTeacherId(),""),"status",req.status(),"startsAt",Objects.toString(req.startsAt(),""),"endsAt",Objects.toString(req.endsAt(),""),"room",Objects.toString(req.room(),""),"reason",Objects.toString(req.reason(),""));
        long course=((Number)pattern.get("course_id")).longValue();notifyStudents((Long)pattern.get("offering_id"),course,(String)pattern.get("group_name"),"SCHEDULE_CHANGED","Изменение занятия",req.status().equals("CANCELLED")?"Занятие отменено на "+req.classDate()+".":"Занятие перенесено на "+actual+".","/schedule","SCHEDULE",id,actor.id());
        audit.record(actor,existing.isEmpty()?"SCHEDULE_EXCEPTION_CREATED":"SCHEDULE_EXCEPTION_UPDATED","SCHEDULE_OVERRIDE",id,existing.isEmpty()?null:existing.get(0),after);
    }
    private Map<String,Object> pattern(long id){List<Map<String,Object>> rows=db.queryForList("SELECT s.*,c.title AS course,m.starts_on,m.ends_on FROM schedule s JOIN courses c ON c.id=s.course_id LEFT JOIN course_offerings o ON o.id=s.offering_id LEFT JOIN semesters m ON m.id=o.semester_id WHERE s.id=? AND s.active FOR UPDATE OF s",id);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Занятие не найдено");return rows.get(0);}
    private void notifyStudents(Long offering,long course,String group,String type,String title,String text,
                                String link,String related,Long id,Long actor) {
        if (offering == null) notifications.forCourseStudents(course,group,type,title,text,link,related,id,actor);
        else for(long student:db.queryForList("SELECT student_id FROM offering_enrollments WHERE offering_id=?",Long.class,offering))
            notifications.forStudent(student,type,title,text,link,related,id,actor);
    }

    static boolean withinTerm(Map<String,Object> row,LocalDate date) {
        return row.get("offering_id")==null || (!date.isBefore(((Date)row.get("starts_on")).toLocalDate())
                && !date.isAfter(((Date)row.get("ends_on")).toLocalDate()));
    }

    private PatternRequest resolve(PatternRequest req) {
        if (req.offeringId()==null) return req;
        var rows=db.queryForList("""
            SELECT o.course_id,g.group_name FROM course_offerings o
            JOIN student_groups g ON g.id=o.student_group_id JOIN semesters m ON m.id=o.semester_id
            WHERE o.id=? AND m.starts_on + ((? - extract(isodow FROM m.starts_on)::int + 7)%7) <= m.ends_on
            """,req.offeringId(),req.dayOfWeek());
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Проведение или день семестра не найден");
        var row=rows.get(0);
        return new PatternRequest((Long)row.get("course_id"),(String)row.get("group_name"),req.dayOfWeek(),
                req.startsAt(),req.endsAt(),req.room(),req.offeringId());
    }
    private void validate(PatternRequest r){if(r.courseId()<=0||r.dayOfWeek()<1||r.dayOfWeek()>7||r.startsAt()==null||r.endsAt()==null||!r.startsAt().isBefore(r.endsAt())||r.room()==null||r.room().isBlank()||r.room().trim().length()>40||r.groupName()==null||r.groupName().isBlank())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Проверьте курс, группу, день, время и аудиторию");}
    private boolean groupExists(String group){Integer n=db.queryForObject("SELECT count(*) FROM student_groups WHERE group_name=? AND active",Integer.class,group);return n!=null&&n>0;}
    private boolean courseExists(long id){Integer n=db.queryForObject("SELECT count(*) FROM courses WHERE id=? AND active",Integer.class,id);return n!=null&&n>0;}
    void validateTeacherChange(long courseId) {
        db.query("SELECT id,day_of_week FROM schedule WHERE active AND offering_id IS NULL AND course_id=?",
            (org.springframework.jdbc.core.RowCallbackHandler) rs ->
                checkConflicts(rs.getLong(1), rs.getInt(2), null), courseId);
    }

    void lockSchedule() {
        // Serialize infrequent administrative writes, including the empty timetable case.
        db.execute("LOCK TABLE schedule, schedule_overrides IN SHARE ROW EXCLUSIVE MODE");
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
        List<Slot> slots = db.query("""
            SELECT s.id,COALESCE(o.teacher_id,c.teacher_id),s.group_name,s.room,s.starts_at,s.ends_at,
                   m.starts_on+((s.day_of_week-extract(isodow FROM m.starts_on)::int+7)%7),m.ends_on
            FROM schedule s JOIN courses c ON c.id=s.course_id
            LEFT JOIN course_offerings o ON o.id=s.offering_id LEFT JOIN semesters m ON m.id=o.semester_id
            WHERE s.active AND c.active AND s.day_of_week=?
            """, (rs,n) -> new Slot(rs.getLong(1),rs.getLong(2),rs.getString(3),rs.getString(4),
                    rs.getObject(5,LocalTime.class),rs.getObject(6,LocalTime.class),
                    Objects.requireNonNullElse(rs.getObject(7,LocalDate.class),LocalDate.MIN),
                    Objects.requireNonNullElse(rs.getObject(8,LocalDate.class),LocalDate.MAX)), weekday);
        verifySlots(id, slots, List.of(), singleDate);
        checkEffective(id,null);
    }

    private void checkEffective(long id, LocalDate actual) {
        boolean conflict=Boolean.TRUE.equals(db.queryForObject("""
            WITH days AS (
                SELECT DISTINCT COALESCE(target_date,class_date) AS actual FROM schedule_overrides
                WHERE status='MOVED' AND (CAST(? AS date) IS NULL OR COALESCE(target_date,class_date)=?)
            ),
            """ + OCCURRENCES + """
            SELECT EXISTS (
                SELECT FROM events a JOIN events b ON a.actual=b.actual
                WHERE a.id=? AND (a.id<>b.id OR a.original<>b.original)
                  AND a.status<>'CANCELLED' AND b.status<>'CANCELLED'
                  AND (a.id=b.id OR (a.starts_at<b.ends_at AND b.starts_at<a.ends_at AND (
                    a.teacher_id=b.teacher_id OR a.group_name IS NULL OR b.group_name IS NULL
                    OR a.group_name=b.group_name OR lower(trim(a.room))=lower(trim(b.room))))))
            """,Boolean.class,actual,actual,id));
        if (conflict) throw new ResponseStatusException(HttpStatus.CONFLICT,"Конфликт даты, группы, аудитории или преподавателя");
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
