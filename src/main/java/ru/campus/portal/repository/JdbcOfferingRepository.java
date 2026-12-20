package ru.campus.portal.repository;

import java.util.*;
import java.time.*;
import java.math.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.campus.portal.service.OfferingService.Offering;

@Repository
public class JdbcOfferingRepository implements OfferingRepository {
    private final JdbcTemplate db;
    public JdbcOfferingRepository(JdbcTemplate db) { this.db = db; }

    @Override
    public List<Offering> list(String role, long person) {
        return db.query("""
                SELECT o.id,c.title,s.name,t.full_name,g.group_name,o.capacity,o.credits,
                       (SELECT COUNT(*) FROM offering_enrollments e WHERE e.offering_id=o.id)
                FROM course_offerings o JOIN courses c ON c.id=o.course_id
                JOIN semesters s ON s.id=o.semester_id JOIN teachers t ON t.id=o.teacher_id
                JOIN student_groups g ON g.id=o.student_group_id
                WHERE ?='ADMIN' OR (?='TEACHER' AND o.teacher_id=?)
                   OR (?='STUDENT' AND EXISTS (SELECT 1 FROM offering_enrollments e
                        WHERE e.offering_id=o.id AND e.student_id=?))
                ORDER BY s.starts_on DESC,c.title,o.id
                """, (rs,i) -> new Offering(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),
                rs.getString(5),rs.getInt(6),rs.getInt(7),rs.getLong(8)), role, role, person, role, person);
    }

    @Override
    public List<Long> create(long semester, long teacher, int section, int credits, int capacity, long course, long group) {
        return db.queryForList("""
                INSERT INTO course_offerings(course_id,semester_id,teacher_id,student_group_id,section_number,credits,capacity)
                SELECT c.id,?, ?,g.id,?,?,? FROM courses c CROSS JOIN student_groups g
                WHERE c.id=? AND g.id=? AND c.active AND g.active RETURNING id
                """, Long.class, semester, teacher, section, credits, capacity, course, group);
    }

    @Override
    public List<Integer> lockCapacity(long id) {
        return db.queryForList("SELECT capacity FROM course_offerings WHERE id=? FOR UPDATE", Integer.class, id);
    }

    @Override
    public Long enrollmentCount(long id) {
        return db.queryForObject("SELECT COUNT(*) FROM offering_enrollments WHERE offering_id=?", Long.class, id);
    }

    @Override
    public List<Long> enroll(long id, long student) {
        return db.queryForList("""
                INSERT INTO offering_enrollments(offering_id,student_id)
                SELECT o.id,s.id FROM course_offerings o JOIN students s ON s.student_group_id=o.student_group_id
                WHERE o.id=? AND s.id=? FOR SHARE OF s RETURNING id
                """, Long.class, id, student);
    }

    @Override
    public List<Long> unchangedGrade(long id, long teacher, long enrollment, String assessment, BigDecimal score, BigDecimal maxScore, String category, BigDecimal weight) {
        return db.queryForList("""
                    SELECT g.id FROM offering_grades g JOIN offering_enrollments e ON e.id=g.enrollment_id
                    JOIN course_offerings o ON o.id=e.offering_id
                    WHERE o.id=? AND o.teacher_id=? AND e.id=? AND g.assessment=? AND g.score=?
                    AND g.max_score=? AND g.category=? AND g.weight=? AND g.assignment_id IS NULL
                    """, Long.class, id, teacher, enrollment, assessment, score, maxScore, category, weight);
    }

    @Override
    public int notifyGrade(long actor, long grade) {
        return db.update("""
                INSERT INTO notifications(user_account_id,type,title,message,link,related_type,related_id,created_by)
                SELECT u.id,'OFFERING_GRADE','Оценка за семестр',c.title || ' · ' || g.assessment || ' · ' || g.score,
                       '/offerings','OFFERING_GRADE',g.id,?
                FROM offering_grades g JOIN offering_enrollments e ON e.id=g.enrollment_id
                JOIN course_offerings o ON o.id=e.offering_id JOIN courses c ON c.id=o.course_id
                JOIN user_accounts u ON u.student_id=e.student_id AND u.enabled WHERE g.id=?
                """, actor, grade);
    }

    @Override
    public List<Map<String,Object>> history(long id, String role, long person) {
        return db.queryForList("""
            SELECT e.id AS "enrollmentId",g.assessment,g.max_score AS "maxScore",g.category,g.weight,
                   g.assignment_id AS "assignmentId",a.created_at AS "changedAt",
                   a.new_value->>'score' AS "previousScore",a.new_value->>'maxScore' AS "previousMax"
              FROM offering_grades g JOIN offering_enrollments e ON g.enrollment_id=e.id
              JOIN course_offerings o ON o.id=e.offering_id
              LEFT JOIN audit_log a ON a.object_type='OFFERING_GRADE' AND a.object_id=g.id
             WHERE o.id=? AND (?='ADMIN' OR (?='TEACHER' AND o.teacher_id=?) OR (?='STUDENT' AND e.student_id=?))
             ORDER BY a.id DESC
            """, id, role, role, person, role, person);
    }

    @Override
    public List<RosterRow> roster(long id, String role, long person) {
        return db.query("""
                SELECT e.id AS enrollment_id,s.id AS student_id,s.full_name,g.assessment,g.score
                FROM course_offerings o
                LEFT JOIN offering_enrollments e ON e.offering_id=o.id
                LEFT JOIN students s ON s.id=e.student_id
                LEFT JOIN offering_grades g ON g.enrollment_id=e.id
                WHERE o.id=? AND (?='ADMIN' OR (?='TEACHER' AND o.teacher_id=?) OR (?='STUDENT' AND e.student_id=?))
                ORDER BY s.full_name,e.id,g.assessment
                """, (rs,i) -> {
            long enrollment = rs.getLong(1);
            Long key = rs.wasNull() ? null : enrollment;
            return new RosterRow(key,rs.getLong(2),rs.getString(3),rs.getString(4),rs.getBigDecimal(5));
        }, id,role,role,person,role,person);
    }

    @Override
    public List<Long> saveGrade(long id, long teacher, long enrollment, String assessment, BigDecimal score, BigDecimal maxScore, String category, BigDecimal weight, boolean defaults) {
        String sql = """
                INSERT INTO offering_grades(enrollment_id,assessment,score,max_score,category,weight,graded_at)
                SELECT e.id,?,?,%s,CURRENT_TIMESTAMP FROM offering_enrollments e
                JOIN course_offerings o ON o.id=e.offering_id
                WHERE o.id=? AND o.teacher_id=? AND e.id=?
                ON CONFLICT(enrollment_id,assessment)
                DO UPDATE SET score=EXCLUDED.score,max_score=EXCLUDED.max_score,category=EXCLUDED.category,
                    weight=EXCLUDED.weight,graded_at=CURRENT_TIMESTAMP
                WHERE offering_grades.assignment_id IS NULL AND
                    (offering_grades.score,offering_grades.max_score,offering_grades.category,offering_grades.weight)
                    IS DISTINCT FROM (EXCLUDED.score,EXCLUDED.max_score,EXCLUDED.category,EXCLUDED.weight)
                RETURNING id
                """.formatted(defaults ? "100,'ASSIGNMENT',1" : "?,?,?");
        Object[] args = defaults ? new Object[]{assessment,score,id,teacher,enrollment}
                : new Object[]{assessment,score,maxScore,category,weight,id,teacher,enrollment};
        return db.queryForList(sql,Long.class,args);
    }
}
