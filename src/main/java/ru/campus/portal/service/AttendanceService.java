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

    public List<Map<String,Object>> teacherCourses(long teacherId){return db.queryForList("SELECT s.id AS \"scheduleId\",c.id AS \"courseId\",c.title,s.group_name AS \"groupName\",s.day_of_week AS \"dayOfWeek\",s.starts_at AS \"startsAt\" FROM courses c JOIN schedule s ON s.course_id=c.id WHERE c.teacher_id=? AND c.active AND s.active ORDER BY c.title,s.group_name,s.day_of_week,s.starts_at",teacherId);}
    public List<Map<String,Object>> roster(long teacherId,long scheduleId,LocalDate date){
        Map<String,Object> session=ownedSchedule(teacherId,scheduleId);
        Integer cancelled=db.queryForObject("SELECT count(*) FROM schedule_overrides WHERE schedule_id=? AND class_date=? AND status='CANCELLED'",Integer.class,scheduleId,date);
        if(cancelled!=null&&cancelled>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Занятие отменено на эту дату");
        return db.queryForList("SELECT st.id AS \"studentId\",st.full_name AS \"fullName\",st.group_name AS \"groupName\",a.status,a.note FROM enrollments e JOIN students st ON st.id=e.student_id LEFT JOIN attendance a ON a.student_id=st.id AND a.schedule_id=? AND a.class_date=? WHERE e.course_id=? AND (? IS NULL OR st.group_name=?) ORDER BY st.full_name",scheduleId,date,session.get("course_id"),session.get("group_name"),session.get("group_name"));
    }
    @Transactional public int save(long teacherId,long scheduleId,LocalDate date,List<Entry> entries,PortalUserDetails actor){
        Map<String,Object> session=ownedSchedule(teacherId,scheduleId);long courseId=((Number)session.get("course_id")).longValue();String group=(String)session.get("group_name");
        int saved=0;
        for(Entry e:entries){
            if(!List.of("PRESENT","ABSENT","LATE","EXCUSED").contains(e.status()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Недопустимый статус посещаемости");
            Integer enrolled=db.queryForObject("SELECT count(*) FROM enrollments en JOIN students st ON st.id=en.student_id WHERE en.student_id=? AND en.course_id=? AND (? IS NULL OR st.group_name=?)",Integer.class,e.studentId(),courseId,group,group);
            if(enrolled==null||enrolled==0)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Студент не записан на эту группу курса");
            List<Map<String,Object>> oldRows=db.queryForList("SELECT status,note FROM attendance WHERE schedule_id=? AND class_date=? AND student_id=?",scheduleId,date,e.studentId());
            Map<String,Object> before=oldRows.isEmpty()?null:oldRows.get(0);
            db.update("INSERT INTO attendance(schedule_id,class_date,student_id,status,note,marked_by) VALUES (?,?,?,?,?,?) ON CONFLICT(schedule_id,class_date,student_id) DO UPDATE SET status=EXCLUDED.status,note=EXCLUDED.note,marked_by=EXCLUDED.marked_by,marked_at=CURRENT_TIMESTAMP",scheduleId,date,e.studentId(),e.status(),e.note()==null?"":e.note().trim(),actor.id());
            Map<String,Object> after=Map.of("status",e.status(),"note",e.note()==null?"":e.note().trim());
            if(before==null||!before.equals(after)){
                audit.record(actor,before==null?"ATTENDANCE_CREATED":"ATTENDANCE_UPDATED","ATTENDANCE",null,before,after);
                notifications.forStudent(e.studentId(),"ATTENDANCE_CHANGED","Посещаемость обновлена","Изменена отметка за занятие от "+date+".","/attendance","ATTENDANCE",scheduleId,actor.id());
            }
            saved++;
        }
        return saved;
    }
    private Map<String,Object> ownedSchedule(long teacherId,long scheduleId){
        List<Map<String,Object>> rows=db.queryForList("SELECT s.id,s.course_id,s.group_name,s.day_of_week,s.starts_at,s.ends_at,c.title FROM schedule s JOIN courses c ON c.id=s.course_id WHERE s.id=? AND s.active AND c.active AND c.teacher_id=?",scheduleId,teacherId);
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Занятие не относится к вашим курсам");
        return rows.get(0);
    }
    public Map<String,Object> summary(long studentId){
        Map<String,Object> overall=db.queryForMap("SELECT count(*) FILTER(WHERE status IN ('PRESENT','LATE')) AS attended,count(*) FILTER(WHERE status='ABSENT') AS absent,count(*) FILTER(WHERE status='LATE') AS late,count(*) FILTER(WHERE status='EXCUSED') AS excused,count(*) AS total FROM attendance WHERE student_id=?",studentId);
        overall.put("rate",rate(overall));
        List<Map<String,Object>> byCourse=db.queryForList("SELECT c.id AS \"courseId\",c.title,count(*) FILTER(WHERE a.status IN ('PRESENT','LATE')) AS attended,count(*) FILTER(WHERE a.status='ABSENT') AS absent,count(*) FILTER(WHERE a.status='LATE') AS late,count(*) FILTER(WHERE a.status='EXCUSED') AS excused,count(*) AS total FROM attendance a JOIN schedule s ON s.id=a.schedule_id JOIN courses c ON c.id=s.course_id WHERE a.student_id=? GROUP BY c.id,c.title ORDER BY c.title",studentId);
        byCourse.forEach(x->x.put("rate",rate(x)));
        return Map.of("overall",overall,"byCourse",byCourse);
    }
    public List<Map<String,Object>> history(long studentId,int requestedLimit){int limit=Math.max(1,Math.min(requestedLimit,100));return db.queryForList("SELECT a.id,a.class_date AS date,a.status,a.note,c.title AS course,s.room,t.full_name AS teacher FROM attendance a JOIN schedule s ON s.id=a.schedule_id JOIN courses c ON c.id=s.course_id JOIN teachers t ON t.id=c.teacher_id WHERE a.student_id=? ORDER BY a.class_date DESC LIMIT ?",studentId,limit);}
    public Map<String,Object> adminSummary(){return db.queryForMap("SELECT count(*) AS total,count(*) FILTER(WHERE status='PRESENT') AS present,count(*) FILTER(WHERE status='ABSENT') AS absent,count(*) FILTER(WHERE status='LATE') AS late,count(*) FILTER(WHERE status='EXCUSED') AS excused,COALESCE(round(100.0*count(*) FILTER(WHERE status IN ('PRESENT','LATE'))/NULLIF(count(*) FILTER(WHERE status<>'EXCUSED'),0),1),0) AS rate FROM attendance");}
    private double rate(Map<String,Object> summary){long total=((Number)summary.get("total")).longValue(),excused=((Number)summary.get("excused")).longValue(),attended=((Number)summary.get("attended")).longValue();return total==excused?0.0:Math.round(attended*1000.0/(total-excused))/10.0;}
    public record Entry(long studentId,String status,String note){}
}
