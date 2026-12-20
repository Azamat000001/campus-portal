package ru.campus.portal.repository;

import java.util.*;
import java.time.*;
import java.math.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAttendanceRepository implements AttendanceRepository {
    private final JdbcTemplate db;
    public JdbcAttendanceRepository(JdbcTemplate db) { this.db = db; }

    @Override
    public List<Map<String,Object>> teacherCourses(long teacher) {
        return db.queryForList("SELECT s.id AS \"scheduleId\",c.id AS \"courseId\",c.title,s.offering_id AS \"offeringId\",o.semester_id AS \"semesterId\",s.group_name AS \"groupName\",COALESCE(extract(isodow FROM COALESCE(x.target_date,x.class_date))::int,s.day_of_week) AS \"dayOfWeek\",COALESCE(x.starts_at,s.starts_at) AS \"startsAt\",COALESCE(x.target_date,x.class_date) AS \"substitutionDate\" FROM courses c JOIN schedule s ON s.course_id=c.id LEFT JOIN course_offerings o ON o.id=s.offering_id LEFT JOIN schedule_overrides x ON x.schedule_id=s.id AND x.substitute_teacher_id=? AND COALESCE(o.teacher_id,c.teacher_id) IS DISTINCT FROM x.substitute_teacher_id WHERE (COALESCE(o.teacher_id,c.teacher_id)=? OR x.id IS NOT NULL) AND c.active AND s.active ORDER BY c.title,s.group_name,s.day_of_week,s.starts_at", teacher, teacher);
    }

    @Override
    public List<Map<String,Object>> offeringRoster(long schedule, LocalDate date, Object offering) {
        return db.queryForList("""
            SELECT st.id AS "studentId",st.full_name AS "fullName",st.group_name AS "groupName",a.status,a.note
            FROM offering_enrollments e JOIN students st ON st.id=e.student_id
            LEFT JOIN attendance a ON a.student_id=st.id AND a.schedule_id=? AND a.class_date=?
            WHERE e.offering_id=? ORDER BY st.full_name
            """, schedule, date, offering);
    }

    @Override
    public List<Map<String,Object>> legacyRoster(long schedule, LocalDate date, Object course, Object group) {
        return db.queryForList("SELECT st.id AS \"studentId\",st.full_name AS \"fullName\",st.group_name AS \"groupName\",a.status,a.note FROM enrollments e JOIN students st ON st.id=e.student_id LEFT JOIN attendance a ON a.student_id=st.id AND a.schedule_id=? AND a.class_date=? WHERE e.course_id=? AND (CAST(? AS text) IS NULL OR st.group_name=?) ORDER BY st.full_name", schedule, date, course, group, group);
    }

    @Override
    public Long saveLesson(long schedule, LocalDate original, LocalDate actual, Object start, Object end, Object room, Object status) {
        return db.queryForObject("""
            INSERT INTO lesson_sessions(schedule_id,class_date,starts_at,ends_at,room,status)
            VALUES (?, ?, CAST(? AS date) + CAST(? AS time), CAST(? AS date) + CAST(? AS time), ?, ?)
            ON CONFLICT(schedule_id,class_date) DO UPDATE SET starts_at=excluded.starts_at,
                ends_at=excluded.ends_at,room=excluded.room,status=excluded.status
            RETURNING id
            """, Long.class, schedule, original, actual, start, actual, end, room, status);
    }

    @Override
    public List<Map<String,Object>> offeringEnrollment(long student, Object offering) {
        return db.queryForList("SELECT id FROM offering_enrollments WHERE student_id=? AND offering_id=?", student, offering);
    }

    @Override
    public List<Map<String,Object>> legacyEnrollment(long student, long course, Object group) {
        return db.queryForList("SELECT en.id FROM enrollments en JOIN students st ON st.id=en.student_id WHERE en.student_id=? AND en.course_id=? AND (CAST(? AS text) IS NULL OR st.group_name=?) FOR SHARE OF en,st", student, course, group, group);
    }

    @Override
    public List<Map<String,Object>> previousMark(long schedule, LocalDate date, long student) {
        return db.queryForList("SELECT status,note FROM attendance WHERE schedule_id=? AND class_date=? AND student_id=?", schedule, date, student);
    }

    @Override
    public Long saveMark(long lesson, long schedule, LocalDate date, long student, String status, String note, long actor) {
        return db.queryForObject("INSERT INTO attendance(lesson_session_id,schedule_id,class_date,student_id,status,note,marked_by) VALUES (?,?,?,?,?,?,?) ON CONFLICT(schedule_id,class_date,student_id) DO UPDATE SET lesson_session_id=EXCLUDED.lesson_session_id,status=EXCLUDED.status,note=EXCLUDED.note,marked_by=EXCLUDED.marked_by,marked_at=CURRENT_TIMESTAMP RETURNING id", Long.class, lesson, schedule, date, student, status, note, actor);
    }

    @Override
    public List<Map<String,Object>> lockOccurrence(long schedule) {
        return db.queryForList("""
            SELECT COALESCE(o.teacher_id,c.teacher_id) AS teacher_id,s.offering_id,m.starts_on,m.ends_on,s.course_id,s.group_name,s.day_of_week,s.starts_at,s.ends_at,s.room FROM schedule s JOIN courses c ON c.id=s.course_id
            LEFT JOIN course_offerings o ON o.id=s.offering_id LEFT JOIN semesters m ON m.id=o.semester_id
            WHERE s.id=? AND s.active AND c.active FOR UPDATE OF s FOR SHARE OF c
            """, schedule);
    }

    @Override
    public List<Map<String,Object>> lockOverrides(long schedule, LocalDate date) {
        return db.queryForList("""
            SELECT class_date,status,starts_at,ends_at,room,substitute_teacher_id,target_date
            FROM schedule_overrides
            WHERE schedule_id=? AND (class_date=? OR target_date=?)
            ORDER BY (target_date IS NOT NULL AND target_date<>class_date AND target_date=?) DESC
            FOR SHARE
            """, schedule, date, date, date);
    }

    @Override
    public Map<String,Object> overall(long student) {
        return db.queryForMap("SELECT count(*) FILTER(WHERE status IN ('PRESENT','LATE')) AS attended,count(*) FILTER(WHERE status='ABSENT') AS absent,count(*) FILTER(WHERE status='LATE') AS late,count(*) FILTER(WHERE status='EXCUSED') AS excused,count(*) AS total FROM attendance WHERE student_id=?", student);
    }

    @Override
    public List<Map<String,Object>> byCourse(long student) {
        return db.queryForList("SELECT c.id AS \"courseId\",c.title,count(*) FILTER(WHERE a.status IN ('PRESENT','LATE')) AS attended,count(*) FILTER(WHERE a.status='ABSENT') AS absent,count(*) FILTER(WHERE a.status='LATE') AS late,count(*) FILTER(WHERE a.status='EXCUSED') AS excused,count(*) AS total FROM attendance a JOIN schedule s ON s.id=a.schedule_id JOIN courses c ON c.id=s.course_id WHERE a.student_id=? GROUP BY c.id,c.title ORDER BY c.title", student);
    }

    @Override
    public List<Map<String,Object>> bySemester(long student) {
        return db.queryForList("""
            SELECT m.id AS "semesterId",m.name AS semester,
                count(*) FILTER(WHERE a.status IN ('PRESENT','LATE')) AS attended,
                count(*) FILTER(WHERE a.status='ABSENT') AS absent,
                count(*) FILTER(WHERE a.status='LATE') AS late,
                count(*) FILTER(WHERE a.status='EXCUSED') AS excused,count(*) AS total
            FROM attendance a JOIN schedule s ON s.id=a.schedule_id
            JOIN course_offerings o ON o.id=s.offering_id JOIN semesters m ON m.id=o.semester_id
            WHERE a.student_id=? GROUP BY m.id,m.name ORDER BY m.starts_on DESC,m.id
            """, student);
    }

    @Override
    public List<Map<String,Object>> history(long student, int limit) {
        return db.queryForList("SELECT a.id,COALESCE(ls.starts_at::date,a.class_date) AS date,a.class_date AS \"originalDate\",a.status,a.note,c.title AS course,COALESCE(ls.room,s.room) AS room,t.full_name AS teacher FROM attendance a LEFT JOIN lesson_sessions ls ON ls.id=a.lesson_session_id JOIN schedule s ON s.id=a.schedule_id JOIN courses c ON c.id=s.course_id LEFT JOIN course_offerings o ON o.id=s.offering_id LEFT JOIN schedule_overrides x ON x.schedule_id=s.id AND x.class_date=a.class_date JOIN teachers t ON t.id=COALESCE(x.substitute_teacher_id,o.teacher_id,c.teacher_id) WHERE a.student_id=? ORDER BY date DESC LIMIT ?", student, limit);
    }

    @Override
    public Map<String,Object> adminSummary() {
        return db.queryForMap("SELECT count(*) AS total,count(*) FILTER(WHERE status='PRESENT') AS present,count(*) FILTER(WHERE status='ABSENT') AS absent,count(*) FILTER(WHERE status='LATE') AS late,count(*) FILTER(WHERE status='EXCUSED') AS excused,COALESCE(round(100.0*count(*) FILTER(WHERE status IN ('PRESENT','LATE'))/NULLIF(count(*) FILTER(WHERE status<>'EXCUSED'),0),1),0) AS rate FROM attendance");
    }
}
