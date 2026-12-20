package ru.campus.portal.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.sql.ResultSet;
import java.sql.SQLException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.campus.portal.model.*;

@Repository
public class JdbcLegacyEnrollmentRepository implements LegacyEnrollmentRepository {
    private final JdbcTemplate db;

    public JdbcLegacyEnrollmentRepository(JdbcTemplate db) {
        this.db = db;
    }

    @Override
    public List<Map<String,Object>> coursesForStudent(long id) {
        return db.queryForList("""
            SELECT c.id,c.title,COALESCE(t.full_name,'Не назначен') teacher
            FROM courses c
            JOIN enrollments e ON e.course_id=c.id
            LEFT JOIN teachers t ON t.id=c.teacher_id
            WHERE e.student_id=?
            ORDER BY c.title
            """,id);
    }

    @Override
    public List<ScheduleItem> schedule(long id) {
        return db.query("""
            SELECT sc.id,c.title course,COALESCE(t.full_name,'Не назначен') teacher,sc.day_of_week,sc.starts_at,sc.ends_at,sc.room
            FROM schedule sc
            JOIN courses c ON c.id=sc.course_id
            LEFT JOIN teachers t ON t.id=c.teacher_id
            JOIN enrollments e ON e.course_id=c.id
            JOIN students st ON st.id=e.student_id
            WHERE e.student_id=? AND (sc.group_name IS NULL OR sc.group_name=st.group_name)
            ORDER BY sc.day_of_week,sc.starts_at
            """, JdbcLegacyEnrollmentRepository::mapSchedule, id);
    }

    @Override
    public List<Map<String,Object>> studentsForCourse(long courseId,long teacherId) {
        return db.queryForList("""
            SELECT s.id,s.full_name AS "fullName",s.group_name AS "groupName"
            FROM enrollments e
            JOIN students s ON s.id=e.student_id
            JOIN courses c ON c.id=e.course_id
            WHERE c.id=? AND c.teacher_id=? AND c.active
            ORDER BY s.full_name
            """,courseId,teacherId);
    }

    @Override
    public Integer enrollmentCount(long studentId,long courseId) {
        return db.queryForObject("""
            SELECT count(*)
            FROM enrollments
            WHERE student_id=? AND course_id=?
            """,Integer.class,studentId,courseId);
    }

    @Override
    public Integer hasRoom(long courseId) {
        return db.queryForObject("""
            SELECT CASE WHEN c.capacity>(SELECT count(*) FROM enrollments e WHERE e.course_id=c.id) THEN 1 ELSE 0 END
            FROM courses c
            WHERE c.id=?
            """,Integer.class,courseId);
    }

    @Override
    public void insert(long studentId,long courseId) {
        db.update("""
            INSERT INTO enrollments(student_id,course_id) VALUES (?,?)
            """,studentId,courseId);
    }

    @Override
    public Integer countEnrollments() {
        return db.queryForObject("""
            SELECT count(*)
            FROM enrollments
            """,Integer.class);
    }

    private static ScheduleItem mapSchedule(ResultSet rs, int row) throws SQLException {
        return new ScheduleItem(rs.getLong("id"), rs.getString("course"), rs.getString("teacher"),
                rs.getInt("day_of_week"), rs.getTime("starts_at").toLocalTime(),
                rs.getTime("ends_at").toLocalTime(), rs.getString("room"));
    }
}
