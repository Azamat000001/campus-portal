package ru.campus.portal.repository;

import java.util.*;
import java.time.*;
import java.math.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcDashboardRepository implements DashboardRepository {
    private final JdbcTemplate db;
    public JdbcDashboardRepository(JdbcTemplate db) { this.db = db; }

    @Override
    public Map<String,Object> studentAcademic(long student) {
        return db.queryForMap("""
          SELECT COALESCE(ROUND(AVG(CASE WHEN avg_score>=90 THEN 4.0 WHEN avg_score>=85 THEN 3.7 WHEN avg_score>=80 THEN 3.3 WHEN avg_score>=75 THEN 3.0 WHEN avg_score>=70 THEN 2.7 WHEN avg_score>=65 THEN 2.3 WHEN avg_score>=60 THEN 2.0 WHEN avg_score>=55 THEN 1.7 WHEN avg_score>=50 THEN 1.0 ELSE 0.0 END)::numeric,2),0) AS gpa,
                 COALESCE(SUM(CASE WHEN avg_score>=60 THEN credits ELSE 0 END),0) AS earned_credits,
                 COALESCE(MAX(required_credits),120) AS required_credits
          FROM (SELECT g.course_id,AVG(g.score) AS avg_score,c.credits,sg.required_credits
                FROM students st JOIN student_groups sg ON sg.id=st.student_group_id
                LEFT JOIN grades g ON g.student_id=st.id LEFT JOIN courses c ON c.id=g.course_id
                WHERE st.id=? GROUP BY g.course_id,c.credits,sg.required_credits) q
          """, student);
    }

    @Override
    public Map<String,Object> studentFinance(long student) {
        return db.queryForMap("SELECT contract_total,contract_paid,contract_total-contract_paid AS debt FROM students WHERE id=?", student);
    }

    @Override
    public List<Map<String,Object>> recentGrades(long student) {
        return db.queryForList("SELECT c.title AS course,g.assessment,g.score,g.graded_at AS \"gradedAt\" FROM grades g JOIN courses c ON c.id=g.course_id WHERE g.student_id=? ORDER BY g.graded_at DESC,g.id DESC LIMIT 5", student);
    }

    @Override
    public List<Map<String,Object>> teacherCourses(long teacher) {
        return db.queryForList("""
                SELECT c.id, c.title, COUNT(e.student_id) AS enrolled
                FROM courses c LEFT JOIN enrollments e ON e.course_id=c.id
                WHERE c.teacher_id=? AND c.active
                GROUP BY c.id, c.title ORDER BY c.title, c.id
                """, teacher);
    }

    @Override
    public Long teacherStudentCount(long teacher) {
        return db.queryForObject("""
                WITH owner AS (SELECT CAST(? AS bigint) AS id)
                SELECT COUNT(DISTINCT student_id) FROM (
                  SELECT e.student_id FROM enrollments e JOIN courses c ON c.id=e.course_id
                  WHERE c.teacher_id=(SELECT id FROM owner) AND c.active
                  UNION ALL
                  SELECT e.student_id FROM offering_enrollments e JOIN course_offerings o ON o.id=e.offering_id
                  WHERE o.teacher_id=(SELECT id FROM owner)
                ) assigned
                """, Long.class, teacher);
    }

    @Override
    public Long teacherPendingCount(long teacher) {
        return db.queryForObject("""
                SELECT COUNT(*) FROM assignment_submissions s
                JOIN assignments a ON a.id=s.assignment_id
                JOIN courses c ON c.id=a.course_id
                LEFT JOIN course_offerings o ON o.id=a.offering_id
                WHERE a.teacher_id=? AND a.published AND a.teacher_id=COALESCE(o.teacher_id,c.teacher_id) AND s.status<>'GRADED'
                """, Long.class, teacher);
    }
}
