package ru.campus.portal.repository;

import java.util.*;
import java.time.*;
import java.math.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcLegacyHistoryRepository implements LegacyHistoryRepository {
    private final JdbcTemplate db;
    public JdbcLegacyHistoryRepository(JdbcTemplate db) { this.db = db; }

    @Override
    public List<Map<String,Object>> gradesForStudent(long student) {
        return db.queryForList("""
            SELECT g.id,g.course_id AS "courseId",c.title AS course,g.assessment,g.score,
                   g.graded_at::text AS "gradedAt",og.enrollment_id AS "mappedEnrollmentId"
              FROM grades g JOIN courses c ON c.id=g.course_id
              LEFT JOIN legacy_grade_mappings m ON m.grade_id=g.id
              LEFT JOIN offering_grades og ON og.id=m.offering_grade_id
             WHERE g.student_id=? ORDER BY g.graded_at DESC,g.id
            """, student);
    }

    @Override
    public List<Map<String,Object>> targetsForStudent(long student) {
        return db.queryForList("""
            SELECT e.id AS "enrollmentId",o.course_id AS "courseId",
                   y.name || ' · ' || s.name AS semester,o.section_number AS "sectionNumber",
                   sg.group_name AS "groupName"
              FROM offering_enrollments e JOIN course_offerings o ON o.id=e.offering_id
              JOIN student_groups sg ON sg.id=o.student_group_id
              JOIN semesters s ON s.id=o.semester_id JOIN academic_years y ON y.id=s.academic_year_id
             WHERE e.student_id=? ORDER BY s.starts_on DESC,e.id
            """, student);
    }

    @Override
    public List<Long> confirmGrade(long grade, long enrollment, long student, long course, String assessment, BigDecimal score, LocalDate date) {
        return db.queryForList("""
            INSERT INTO offering_grades(enrollment_id,assessment,score)
            SELECT e.id,g.assessment,g.score
              FROM grades g JOIN offering_enrollments e ON e.student_id=g.student_id
              JOIN course_offerings o ON o.id=e.offering_id AND o.course_id=g.course_id
             WHERE g.id=? AND e.id=? AND g.student_id=? AND g.course_id=?
               AND g.assessment=? AND g.score=? AND g.graded_at=?
               AND NOT EXISTS (SELECT FROM legacy_grade_mappings m WHERE m.grade_id=g.id)
             FOR UPDATE OF g
            ON CONFLICT DO NOTHING RETURNING id
            """, Long.class, grade, enrollment, student, course, assessment, score, date);
    }

    @Override
    public int recordMapping(long grade, long target, long actor, BigDecimal score, String assessment, LocalDate date) {
        return db.update("""
            INSERT INTO legacy_grade_mappings(grade_id,offering_grade_id,confirmed_by,
                original_score,original_assessment,original_graded_at) VALUES (?,?,?,?,?,?)
            """, grade, target, actor, score, assessment, date);
    }
}
