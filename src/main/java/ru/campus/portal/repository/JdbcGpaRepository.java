package ru.campus.portal.repository;

import java.util.*;
import java.time.*;
import java.math.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.campus.portal.service.GpaService.Attempt;

@Repository
public class JdbcGpaRepository implements GpaRepository {
    private final JdbcTemplate db;
    public JdbcGpaRepository(JdbcTemplate db) { this.db = db; }

    @Override
    public List<Attempt> attempts(long student) {
        return db.query("""
            SELECT s.id,s.name,o.course_id,o.credits,
                   SUM(g.score*100*g.weight/g.max_score)/SUM(g.weight)
              FROM offering_enrollments e JOIN offering_grades g ON g.enrollment_id=e.id
              JOIN course_offerings o ON o.id=e.offering_id JOIN semesters s ON s.id=o.semester_id
             WHERE e.student_id=?
             GROUP BY s.id,o.id,e.id
             ORDER BY s.ends_on DESC,s.id DESC,e.enrolled_at DESC,e.id DESC
            """, (rs,i)->new Attempt(rs.getLong(1),rs.getString(2),rs.getLong(3),rs.getInt(4),
                    rs.getBigDecimal(5)), student);
    }
}
