package ru.campus.portal.service;

import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import ru.campus.portal.repository.TermRepository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class TermService {
    private final TermRepository repository;
    private final AuditService audit;

    public TermService(TermRepository repository, AuditService audit) {
        this.repository = repository;
        this.audit = audit;
    }

    public record YearInput(@NotBlank @Size(max=80) String name, @NotNull LocalDate startsOn,
                            @NotNull LocalDate endsOn) {}
    public record SemesterInput(@NotBlank @Size(max=80) String name, @NotNull LocalDate startsOn,
                                @NotNull LocalDate endsOn, @Positive long academicYearId) {}
    public record Year(long id, String name, LocalDate startsOn, LocalDate endsOn) {}
    public record Semester(long id, String name, LocalDate startsOn, LocalDate endsOn, long academicYearId) {}
    public record Catalog(List<Year> years, List<Semester> semesters) {}

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public Catalog list() {
        var years = repository.years();
        var semesters = repository.semesters();
        return new Catalog(years, semesters);
    }

    @Transactional
    public long createYear(YearInput input, PortalUserDetails actor) {
        validate(input.startsOn(), input.endsOn());
        long id = repository.createYear(input.name().strip(), input.startsOn(), input.endsOn());
        audit.record(actor, "ACADEMIC_YEAR_CREATED", "ACADEMIC_YEAR", id, null, input);
        return id;
    }

    @Transactional
    public long createSemester(SemesterInput input, PortalUserDetails actor) {
        validate(input.startsOn(), input.endsOn());
        var ids = repository.createSemester(input.name().strip(), input.startsOn(), input.endsOn(), input.academicYearId());
        if (ids.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Выберите существующий учебный год и даты семестра в его пределах");
        long id = ids.get(0);
        audit.record(actor, "SEMESTER_CREATED", "SEMESTER", id, null, input);
        return id;
    }

    private static void validate(LocalDate start, LocalDate end) {
        if (!start.isBefore(end) || start.getYear() < 1 || end.getYear() > 9999)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Проверьте даты начала и окончания периода");
    }
}
