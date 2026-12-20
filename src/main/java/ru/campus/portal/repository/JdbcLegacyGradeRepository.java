package ru.campus.portal.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.campus.portal.model.Grade;

@Repository
public class JdbcLegacyGradeRepository implements LegacyGradeRepository {
    private final JdbcTemplate db;

    public JdbcLegacyGradeRepository(JdbcTemplate db) {
        this.db = db;
    }

    private static final String SNAPSHOT = """
            SELECT id,score,assessment,graded_at FROM grades
            WHERE student_id=? AND course_id=? AND assessment=?
            """;

    @Override
    public List<java.util.Map<String, Object>> snapshots(long studentId, long courseId, String assessment) {
        return db.queryForList(SNAPSHOT, studentId, courseId, assessment);
    }

    @Override
    public java.util.Map<String, Object> snapshot(long studentId, long courseId, String assessment) {
        return db.queryForMap(SNAPSHOT, studentId, courseId, assessment);
    }

    @Override
    public List<Grade> grades(long id) {
        return db.query("""
            SELECT g.id,s.full_name student,c.title course,g.score,g.assessment,g.graded_at
            FROM grades g
            JOIN students s ON s.id=g.student_id
            JOIN courses c ON c.id=g.course_id
            WHERE g.student_id=?
            ORDER BY g.graded_at DESC
            """, JdbcLegacyGradeRepository::mapGrade, id);
    }

    @Override
    public List<Grade> allGrades() {
        return db.query("""
            SELECT g.id,s.full_name student,c.title course,g.score,g.assessment,g.graded_at
            FROM grades g
            JOIN students s ON s.id=g.student_id
            JOIN courses c ON c.id=g.course_id
            ORDER BY g.graded_at DESC
            """, JdbcLegacyGradeRepository::mapGrade);
    }

    @Override
    public List<Grade> gradesForTeacher(long teacherId) {
        return db.query("""
            SELECT g.id,s.full_name student,c.title course,g.score,g.assessment,g.graded_at
            FROM grades g
            JOIN students s ON s.id=g.student_id
            JOIN courses c ON c.id=g.course_id
            WHERE c.teacher_id=?
            ORDER BY g.graded_at DESC
            """, JdbcLegacyGradeRepository::mapGrade, teacherId);
    }

    @Override
    public void grade(long sid,long cid,double score,String assessment) {
        db.update("""
            INSERT INTO grades(student_id,course_id,score,assessment) VALUES (?,?,?,?) ON CONFLICT(student_id,course_id,assessment)
            DO UPDATE SET score=EXCLUDED.score,graded_at=CURRENT_DATE
            """,sid,cid,score,assessment);
    }

    private static Grade mapGrade(ResultSet rs, int row) throws SQLException {
        return new Grade(rs.getLong("id"), rs.getString("student"), rs.getString("course"),
                rs.getDouble("score"), rs.getString("assessment"), rs.getDate("graded_at").toLocalDate());
    }
}
