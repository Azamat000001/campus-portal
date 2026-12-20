package ru.campus.portal.service;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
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
public class LegacyHistoryService {
    private final JdbcTemplate db;
    private final AuditService audit;
    public LegacyHistoryService(JdbcTemplate db, AuditService audit) {
        this.db = db;
        this.audit = audit;
    }

    public record Confirmation(@Positive long gradeId, @Positive long enrollmentId,
                               @Positive long studentId, @Positive long courseId,
                               @NotBlank @Size(max=120) String assessment,
                               @NotNull @DecimalMin("0") @DecimalMax("100")
                               @Digits(integer=3,fraction=1) BigDecimal score,
                               @NotNull LocalDate gradedAt, @AssertTrue boolean confirmed) {}
    public record Mapping(long gradeId, long offeringGradeId) {}
    public record Review(List<Map<String,Object>> grades, List<Map<String,Object>> targets) {}

    private static void authorize(PortalUserDetails actor) {
        if (actor == null || !actor.enabled() || !"ADMIN".equals(actor.role())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Требуются права администратора");
        }
    }

    @Transactional(readOnly=true)
    public Review review(long studentId, PortalUserDetails actor) {
        authorize(actor);
        if (studentId < 1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var grades = db.queryForList("""
            SELECT g.id,g.course_id AS "courseId",c.title AS course,g.assessment,g.score,
                   g.graded_at::text AS "gradedAt",og.enrollment_id AS "mappedEnrollmentId"
              FROM grades g JOIN courses c ON c.id=g.course_id
              LEFT JOIN legacy_grade_mappings m ON m.grade_id=g.id
              LEFT JOIN offering_grades og ON og.id=m.offering_grade_id
             WHERE g.student_id=? ORDER BY g.graded_at DESC,g.id
            """,studentId);
        var targets = db.queryForList("""
            SELECT e.id AS "enrollmentId",o.course_id AS "courseId",
                   y.name || ' · ' || s.name AS semester,o.section_number AS "sectionNumber",
                   sg.group_name AS "groupName"
              FROM offering_enrollments e JOIN course_offerings o ON o.id=e.offering_id
              JOIN student_groups sg ON sg.id=o.student_group_id
              JOIN semesters s ON s.id=o.semester_id JOIN academic_years y ON y.id=s.academic_year_id
             WHERE e.student_id=? ORDER BY s.starts_on DESC,e.id
            """,studentId);
        return new Review(grades,targets);
    }

    @Transactional
    public Mapping confirm(Confirmation input, PortalUserDetails actor) {
        authorize(actor);
        if (!input.confirmed() || input.assessment().strip().startsWith("Задание #")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Подтвердите перенос обычной оценки");
        }
        // Lock the source, compare the exact reviewed snapshot and match both student and course.
        var ids = db.queryForList("""
            INSERT INTO offering_grades(enrollment_id,assessment,score)
            SELECT e.id,g.assessment,g.score
              FROM grades g JOIN offering_enrollments e ON e.student_id=g.student_id
              JOIN course_offerings o ON o.id=e.offering_id AND o.course_id=g.course_id
             WHERE g.id=? AND e.id=? AND g.student_id=? AND g.course_id=?
               AND g.assessment=? AND g.score=? AND g.graded_at=?
               AND NOT EXISTS (SELECT FROM legacy_grade_mappings m WHERE m.grade_id=g.id)
             FOR UPDATE OF g
            ON CONFLICT DO NOTHING RETURNING id
            """,Long.class,input.gradeId(),input.enrollmentId(),input.studentId(),input.courseId(),
                input.assessment(),input.score(),input.gradedAt());
        if (ids.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Проверьте зачисление, исходную оценку и отсутствие дубликата");
        long targetId = ids.get(0);
        // Concurrent confirmations to different terms race on the PK. The losing insert rolls back.
        db.update("""
            INSERT INTO legacy_grade_mappings(grade_id,offering_grade_id,confirmed_by,
                original_score,original_assessment,original_graded_at) VALUES (?,?,?,?,?,?)
            """,input.gradeId(),targetId,actor.id(),input.score(),input.assessment(),input.gradedAt());
        audit.record(actor,"LEGACY_GRADE_CONFIRMED","OFFERING_GRADE",targetId,null,input);
        return new Mapping(input.gradeId(),targetId);
    }
}
