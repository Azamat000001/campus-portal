package ru.campus.portal.service;

import ru.campus.portal.exception.ConflictException;
import ru.campus.portal.exception.ValidationException;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import ru.campus.portal.repository.LegacyHistoryRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class LegacyHistoryService {
    private final LegacyHistoryRepository repository;
    private final AuditService audit;
    public LegacyHistoryService(LegacyHistoryRepository repository, AuditService audit) {
        this.repository = repository;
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
        if (studentId < 1) throw new ValidationException();
        var grades = repository.gradesForStudent(studentId);
        var targets = repository.targetsForStudent(studentId);
        return new Review(grades,targets);
    }

    @Transactional
    public Mapping confirm(Confirmation input, PortalUserDetails actor) {
        authorize(actor);
        if (!input.confirmed() || input.assessment().strip().startsWith("Задание #")) {
            throw new ValidationException("Подтвердите перенос обычной оценки");
        }
        // Lock the source, compare the exact reviewed snapshot and match both student and course.
        var ids = repository.confirmGrade(input.gradeId(), input.enrollmentId(), input.studentId(), input.courseId(), input.assessment(), input.score(), input.gradedAt());
        if (ids.isEmpty()) throw new ConflictException(
                "Проверьте зачисление, исходную оценку и отсутствие дубликата");
        long targetId = ids.get(0);
        // Concurrent confirmations to different terms race on the PK. The losing insert rolls back.
        repository.recordMapping(input.gradeId(), targetId, actor.id(), input.score(), input.assessment(), input.gradedAt());
        audit.record(actor,"LEGACY_GRADE_CONFIRMED","OFFERING_GRADE",targetId,null,input);
        return new Mapping(input.gradeId(),targetId);
    }
}
