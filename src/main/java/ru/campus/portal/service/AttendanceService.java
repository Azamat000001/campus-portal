package ru.campus.portal.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class AttendanceService {
    private final JdbcTemplate db;
    private final AuditService audit;
    private final NotificationService notifications;
    public AttendanceService(JdbcTemplate db,AuditService audit,NotificationService notifications){this.db=db;this.audit=audit;this.notifications=notifications;}

    public List<Map<String,Object>> teacherCourses(long teacherId){return db.queryForList("SELECT s.id AS \"scheduleId\",c.id AS \"courseId\",c.title,s.offering_id AS \"offeringId\",o.semester_id AS \"semesterId\",s.group_name AS \"groupName\",COALESCE(extract(isodow FROM COALESCE(x.target_date,x.class_date))::int,s.day_of_week) AS \"dayOfWeek\",COALESCE(x.starts_at,s.starts_at) AS \"startsAt\",COALESCE(x.target_date,x.class_date) AS \"substitutionDate\" FROM courses c JOIN schedule s ON s.course_id=c.id LEFT JOIN course_offerings o ON o.id=s.offering_id LEFT JOIN schedule_overrides x ON x.schedule_id=s.id AND x.substitute_teacher_id=? AND COALESCE(o.teacher_id,c.teacher_id) IS DISTINCT FROM x.substitute_teacher_id WHERE (COALESCE(o.teacher_id,c.teacher_id)=? OR x.id IS NOT NULL) AND c.active AND s.active ORDER BY c.title,s.group_name,s.day_of_week,s.starts_at",teacherId,teacherId);}
    @Transactional
    public List<Map<String,Object>> roster(long teacherId,long scheduleId,LocalDate date){
        Map<String,Object> session=occurrence(teacherId,scheduleId,date);
        date=(LocalDate)session.get("original");
        if(session.get("offering_id")!=null) return db.queryForList("""
            SELECT st.id AS "studentId",st.full_name AS "fullName",st.group_name AS "groupName",a.status,a.note
            FROM offering_enrollments e JOIN students st ON st.id=e.student_id
            LEFT JOIN attendance a ON a.student_id=st.id AND a.schedule_id=? AND a.class_date=?
            WHERE e.offering_id=? ORDER BY st.full_name
            """,scheduleId,date,session.get("offering_id"));
        return db.queryForList("SELECT st.id AS \"studentId\",st.full_name AS \"fullName\",st.group_name AS \"groupName\",a.status,a.note FROM enrollments e JOIN students st ON st.id=e.student_id LEFT JOIN attendance a ON a.student_id=st.id AND a.schedule_id=? AND a.class_date=? WHERE e.course_id=? AND (CAST(? AS text) IS NULL OR st.group_name=?) ORDER BY st.full_name",scheduleId,date,session.get("course_id"),session.get("group_name"),session.get("group_name"));
    }
    @Transactional public int save(long teacherId,long scheduleId,LocalDate date,List<Entry> entries,PortalUserDetails actor){
        if (!"TEACHER".equals(actor.role()) || actor.personId()!=teacherId)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        validateEntries(entries);
        Map<String,Object> session=occurrence(teacherId,scheduleId,date);
        LocalDate actual=date;
        date=(LocalDate)session.get("original");
        Long lessonId = db.queryForObject("""
            INSERT INTO lesson_sessions(schedule_id,class_date,starts_at,ends_at,room,status)
            VALUES (?, ?, CAST(? AS date) + CAST(? AS time), CAST(? AS date) + CAST(? AS time), ?, ?)
            ON CONFLICT(schedule_id,class_date) DO UPDATE SET starts_at=excluded.starts_at,
                ends_at=excluded.ends_at,room=excluded.room,status=excluded.status
            RETURNING id
            """, Long.class, scheduleId, date, actual, session.get("starts_at"), actual, session.get("ends_at"),
                session.get("room"), session.get("status"));
        long courseId=((Number)session.get("course_id")).longValue();String group=(String)session.get("group_name");
        int saved=0;
        for(Entry e:entries){

            List<Map<String,Object>> enrolled=session.get("offering_id")!=null
                    ?db.queryForList("SELECT id FROM offering_enrollments WHERE student_id=? AND offering_id=?",e.studentId(),session.get("offering_id"))
                    :db.queryForList("SELECT en.id FROM enrollments en JOIN students st ON st.id=en.student_id WHERE en.student_id=? AND en.course_id=? AND (CAST(? AS text) IS NULL OR st.group_name=?) FOR SHARE OF en,st",e.studentId(),courseId,group,group);
            if(enrolled.isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Студент не записан на эту группу курса");
            List<Map<String,Object>> oldRows=db.queryForList("SELECT status,note FROM attendance WHERE schedule_id=? AND class_date=? AND student_id=?",scheduleId,date,e.studentId());
            Map<String,Object> before=oldRows.isEmpty()?null:oldRows.get(0);
            Long attendanceId=db.queryForObject("INSERT INTO attendance(lesson_session_id,schedule_id,class_date,student_id,status,note,marked_by) VALUES (?,?,?,?,?,?,?) ON CONFLICT(schedule_id,class_date,student_id) DO UPDATE SET lesson_session_id=EXCLUDED.lesson_session_id,status=EXCLUDED.status,note=EXCLUDED.note,marked_by=EXCLUDED.marked_by,marked_at=CURRENT_TIMESTAMP RETURNING id",Long.class,lessonId,scheduleId,date,e.studentId(),e.status(),e.note()==null?"":e.note().trim(),actor.id());
            Map<String,Object> after=Map.of("status",e.status(),"note",e.note()==null?"":e.note().trim());
            if(before==null||!before.equals(after)){
                audit.record(actor,before==null?"ATTENDANCE_CREATED":"ATTENDANCE_UPDATED","ATTENDANCE",attendanceId,before,after);
                notifications.forStudent(e.studentId(),"ATTENDANCE_CHANGED","Посещаемость обновлена","Изменена отметка за занятие от "+actual+".","/attendance","ATTENDANCE",attendanceId,actor.id());
            }
            saved++;
        }
        return saved;
    }
    static void validateEntries(List<Entry> entries) {
        var seen = new java.util.HashSet<Long>();
        if (entries == null || entries.isEmpty())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Нет отметок");
        for (Entry e : entries) {
            if (e == null || e.studentId() <= 0 || !seen.add(e.studentId()) || e.status() == null
                    || !List.of("PRESENT","ABSENT","LATE","EXCUSED").contains(e.status())
                    || (e.note() != null && e.note().length() > 500))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Проверьте отметки и комментарии");
        }
    }

    private Map<String,Object> occurrence(long teacherId, long scheduleId, LocalDate date) {
        if (date == null || date.isAfter(LocalDate.now(java.time.ZoneId.of("Asia/Bishkek"))))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Проверьте дату занятия");
        var rows = db.queryForList("""
            SELECT COALESCE(o.teacher_id,c.teacher_id) AS teacher_id,s.offering_id,m.starts_on,m.ends_on,s.course_id,s.group_name,s.day_of_week,s.starts_at,s.ends_at,s.room FROM schedule s JOIN courses c ON c.id=s.course_id
            LEFT JOIN course_offerings o ON o.id=s.offering_id LEFT JOIN semesters m ON m.id=o.semester_id
            WHERE s.id=? AND s.active AND c.active FOR UPDATE OF s FOR SHARE OF c
            """,scheduleId);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Занятие не относится к вашим курсам");
        var session = new java.util.HashMap<>(rows.get(0));
        var overrides = db.queryForList("""
            SELECT class_date,status,starts_at,ends_at,room,substitute_teacher_id,target_date
            FROM schedule_overrides
            WHERE schedule_id=? AND (class_date=? OR target_date=?)
            ORDER BY (target_date IS NOT NULL AND target_date<>class_date AND target_date=?) DESC
            FOR SHARE
            """,scheduleId,date,date,date);
        var change = overrides.isEmpty() ? Map.<String,Object>of() : overrides.get(0);
        Object teacher = change.get("substitute_teacher_id");
        if (teacher==null) teacher=session.get("teacher_id");
        if (!Long.valueOf(teacherId).equals(teacher))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Занятие не относится к вашим курсам");
        LocalDate original = change.isEmpty() ? date : ((java.sql.Date)change.get("class_date")).toLocalDate();
        if (!ScheduleService.withinTerm(session,date) || original.getDayOfWeek().getValue()!=((Number)session.get("day_of_week")).intValue()
                || (change.get("target_date")!=null && !date.equals(((java.sql.Date)change.get("target_date")).toLocalDate())))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"В этот день нет занятия");
        if ("CANCELLED".equals(change.get("status")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Занятие отменено на эту дату");
        session.put("original",original);
        session.put("status","SCHEDULED");
        change.forEach((k,v) -> { if (v != null) session.put(k,v); });
        return session;
    }
    public Map<String,Object> summary(long studentId){
        Map<String,Object> overall=db.queryForMap("SELECT count(*) FILTER(WHERE status IN ('PRESENT','LATE')) AS attended,count(*) FILTER(WHERE status='ABSENT') AS absent,count(*) FILTER(WHERE status='LATE') AS late,count(*) FILTER(WHERE status='EXCUSED') AS excused,count(*) AS total FROM attendance WHERE student_id=?",studentId);
        overall.put("rate",rate(overall));
        List<Map<String,Object>> byCourse=db.queryForList("SELECT c.id AS \"courseId\",c.title,count(*) FILTER(WHERE a.status IN ('PRESENT','LATE')) AS attended,count(*) FILTER(WHERE a.status='ABSENT') AS absent,count(*) FILTER(WHERE a.status='LATE') AS late,count(*) FILTER(WHERE a.status='EXCUSED') AS excused,count(*) AS total FROM attendance a JOIN schedule s ON s.id=a.schedule_id JOIN courses c ON c.id=s.course_id WHERE a.student_id=? GROUP BY c.id,c.title ORDER BY c.title",studentId);
        byCourse.forEach(x->x.put("rate",rate(x)));
        var bySemester=db.queryForList("""
            SELECT m.id AS "semesterId",m.name AS semester,
                count(*) FILTER(WHERE a.status IN ('PRESENT','LATE')) AS attended,
                count(*) FILTER(WHERE a.status='ABSENT') AS absent,
                count(*) FILTER(WHERE a.status='LATE') AS late,
                count(*) FILTER(WHERE a.status='EXCUSED') AS excused,count(*) AS total
            FROM attendance a JOIN schedule s ON s.id=a.schedule_id
            JOIN course_offerings o ON o.id=s.offering_id JOIN semesters m ON m.id=o.semester_id
            WHERE a.student_id=? GROUP BY m.id,m.name ORDER BY m.starts_on DESC,m.id
            """,studentId);
        bySemester.forEach(x->x.put("rate",rate(x)));
        return Map.of("overall",overall,"byCourse",byCourse,"bySemester",bySemester);
    }
    public List<Map<String,Object>> history(long studentId,int requestedLimit){int limit=Math.max(1,Math.min(requestedLimit,100));return db.queryForList("SELECT a.id,COALESCE(ls.starts_at::date,a.class_date) AS date,a.class_date AS \"originalDate\",a.status,a.note,c.title AS course,COALESCE(ls.room,s.room) AS room,t.full_name AS teacher FROM attendance a LEFT JOIN lesson_sessions ls ON ls.id=a.lesson_session_id JOIN schedule s ON s.id=a.schedule_id JOIN courses c ON c.id=s.course_id LEFT JOIN course_offerings o ON o.id=s.offering_id LEFT JOIN schedule_overrides x ON x.schedule_id=s.id AND x.class_date=a.class_date JOIN teachers t ON t.id=COALESCE(x.substitute_teacher_id,o.teacher_id,c.teacher_id) WHERE a.student_id=? ORDER BY date DESC LIMIT ?",studentId,limit);}
    public Map<String,Object> adminSummary(){return db.queryForMap("SELECT count(*) AS total,count(*) FILTER(WHERE status='PRESENT') AS present,count(*) FILTER(WHERE status='ABSENT') AS absent,count(*) FILTER(WHERE status='LATE') AS late,count(*) FILTER(WHERE status='EXCUSED') AS excused,COALESCE(round(100.0*count(*) FILTER(WHERE status IN ('PRESENT','LATE'))/NULLIF(count(*) FILTER(WHERE status<>'EXCUSED'),0),1),0) AS rate FROM attendance");}
    private double rate(Map<String,Object> summary){long total=((Number)summary.get("total")).longValue(),excused=((Number)summary.get("excused")).longValue(),attended=((Number)summary.get("attended")).longValue();return total==excused?0.0:Math.round(attended*1000.0/(total-excused))/10.0;}
    public record Entry(long studentId,String status,String note){}
}
