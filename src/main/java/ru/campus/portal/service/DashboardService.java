package ru.campus.portal.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class DashboardService {
    private final JdbcTemplate db;private final AttendanceService attendance;private final NotificationService notifications;private final ScheduleService schedule;
    public DashboardService(JdbcTemplate db,AttendanceService attendance,NotificationService notifications,ScheduleService schedule){this.db=db;this.attendance=attendance;this.notifications=notifications;this.schedule=schedule;}
    public Map<String,Object> student(long studentId,PortalUserDetails user){
        Map<String,Object> academic=db.queryForMap("""
          SELECT COALESCE(ROUND(AVG(CASE WHEN avg_score>=90 THEN 4.0 WHEN avg_score>=85 THEN 3.7 WHEN avg_score>=80 THEN 3.3 WHEN avg_score>=75 THEN 3.0 WHEN avg_score>=70 THEN 2.7 WHEN avg_score>=65 THEN 2.3 WHEN avg_score>=60 THEN 2.0 WHEN avg_score>=55 THEN 1.7 WHEN avg_score>=50 THEN 1.0 ELSE 0.0 END)::numeric,2),0) AS gpa,
                 COALESCE(SUM(CASE WHEN avg_score>=60 THEN credits ELSE 0 END),0) AS earned_credits,
                 COALESCE(MAX(required_credits),120) AS required_credits
          FROM (SELECT g.course_id,AVG(g.score) AS avg_score,c.credits,sg.required_credits
                FROM students st JOIN student_groups sg ON sg.id=st.student_group_id
                LEFT JOIN grades g ON g.student_id=st.id LEFT JOIN courses c ON c.id=g.course_id
                WHERE st.id=? GROUP BY g.course_id,c.credits,sg.required_credits) q
          """,studentId);
        Map<String,Object> student=db.queryForMap("SELECT contract_total,contract_paid,contract_total-contract_paid AS debt FROM students WHERE id=?",studentId);
        Map<String,Object> attendanceStats=attendance.summary(studentId);
        List<Map<String,Object>> marks=db.queryForList("SELECT c.title AS course,g.assessment,g.score,g.graded_at AS \"gradedAt\" FROM grades g JOIN courses c ON c.id=g.course_id WHERE g.student_id=? ORDER BY g.graded_at DESC,g.id DESC LIMIT 5",studentId);
        List<Map<String,Object>> upcoming=nextEvents(user);
        List<Map<String,Object>> recentNotifications=notifications.list(user.id(),5);
        int earned=((Number)academic.get("earned_credits")).intValue(),required=((Number)academic.get("required_credits")).intValue();
        Map<String,Object> kpis=new LinkedHashMap<>();kpis.put("gpa",academic.get("gpa"));kpis.put("earnedCredits",earned);kpis.put("requiredCredits",required);kpis.put("curriculumPercent",required==0?0:Math.min(100,Math.round(earned*100.0/required)));kpis.put("attendancePercent",((Map<?,?>)attendanceStats.get("overall")).get("rate"));kpis.put("debt",student.get("debt"));
        return Map.of("kpis",kpis,"attendance",attendanceStats,"upcoming",upcoming,"recentGrades",marks,"notifications",recentNotifications,"unreadNotifications",notifications.unreadCount(user.id()));
    }
    private List<Map<String,Object>> nextEvents(PortalUserDetails user){
        LocalDate today=LocalDate.now();List<Map<String,Object>> events=convert(schedule.week(user,today,null));
        List<Map<String,Object>> future=events.stream().filter(e->!"CANCELLED".equals(e.get("status"))&&(!LocalDate.parse(String.valueOf(e.get("date"))).isBefore(today))&&(LocalDate.parse(String.valueOf(e.get("date"))).isAfter(today)||LocalTime.parse(String.valueOf(e.get("startsAt"))).isAfter(LocalTime.now()))).limit(5).toList();
        if(!future.isEmpty())return future;
        return convert(schedule.week(user,today.plusWeeks(1),null)).stream().filter(e->!"CANCELLED".equals(e.get("status"))).limit(5).toList();
    }
    private List<Map<String,Object>> convert(List<ru.campus.portal.model.CalendarEvent> events){return events.stream().map(e->{Map<String,Object> m=new LinkedHashMap<>();m.put("scheduleId",e.scheduleId());m.put("courseId",e.courseId());m.put("course",e.course());m.put("teacher",e.teacher());m.put("date",e.date());m.put("startsAt",e.startsAt());m.put("endsAt",e.endsAt());m.put("room",e.room());m.put("status",e.status());return m;}).toList();}

    public Map<String,Object> teacher(PortalUserDetails user) {
        long teacherId = user.personId();
        var courses = db.queryForList("""
                SELECT c.id, c.title, COUNT(e.student_id) AS enrolled
                FROM courses c LEFT JOIN enrollments e ON e.course_id=c.id
                WHERE c.teacher_id=? AND c.active
                GROUP BY c.id, c.title ORDER BY c.title, c.id
                """, teacherId);
        Long students = db.queryForObject("""
                WITH owner AS (SELECT CAST(? AS bigint) AS id)
                SELECT COUNT(DISTINCT student_id) FROM (
                  SELECT e.student_id FROM enrollments e JOIN courses c ON c.id=e.course_id
                  WHERE c.teacher_id=(SELECT id FROM owner) AND c.active
                  UNION ALL
                  SELECT e.student_id FROM offering_enrollments e JOIN course_offerings o ON o.id=e.offering_id
                  WHERE o.teacher_id=(SELECT id FROM owner)
                ) assigned
                """, Long.class, teacherId);
        Long pending = db.queryForObject("""
                SELECT COUNT(*) FROM assignment_submissions s
                JOIN assignments a ON a.id=s.assignment_id
                JOIN courses c ON c.id=a.course_id
                LEFT JOIN course_offerings o ON o.id=a.offering_id
                WHERE a.teacher_id=? AND a.published AND a.teacher_id=COALESCE(o.teacher_id,c.teacher_id) AND s.status<>'GRADED'
                """, Long.class, teacherId);
        return Map.of("courses", courses, "students", students, "pending", pending,
                "upcoming", nextEvents(user), "notifications", notifications.list(user.id(), 5));
    }
}
