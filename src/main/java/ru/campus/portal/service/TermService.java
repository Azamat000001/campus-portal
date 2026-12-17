package ru.campus.portal.service;

import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class TermService {
    private final JdbcTemplate db;
    private final AuditService audit;

    public TermService(JdbcTemplate db, AuditService audit) {
        this.db = db;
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
        var years = db.query("SELECT id,name,starts_on,ends_on FROM academic_years ORDER BY starts_on DESC,id",
                (rs, i) -> new Year(rs.getLong(1), rs.getString(2), rs.getObject(3, LocalDate.class),
                        rs.getObject(4, LocalDate.class)));
        var semesters = db.query("SELECT id,name,starts_on,ends_on,academic_year_id FROM semesters ORDER BY starts_on DESC,id",
                (rs, i) -> new Semester(rs.getLong(1), rs.getString(2), rs.getObject(3, LocalDate.class),
                        rs.getObject(4, LocalDate.class), rs.getLong(5)));
        return new Catalog(years, semesters);
    }

    @Transactional
    public long createYear(YearInput input, PortalUserDetails actor) {
        validate(input.startsOn(), input.endsOn());
        long id = db.queryForObject("INSERT INTO academic_years(name,starts_on,ends_on) VALUES (?,?,?) RETURNING id",
                Long.class, input.name().strip(), input.startsOn(), input.endsOn());
        audit.record(actor, "ACADEMIC_YEAR_CREATED", "ACADEMIC_YEAR", id, null, input);
        return id;
    }

    @Transactional
    public long createSemester(SemesterInput input, PortalUserDetails actor) {
        validate(input.startsOn(), input.endsOn());
        var ids = db.queryForList("""
                INSERT INTO semesters(academic_year_id,year_starts_on,year_ends_on,name,starts_on,ends_on)
                SELECT id,starts_on,ends_on,?,?,? FROM academic_years
                WHERE id=? AND starts_on<=? AND ends_on>=? RETURNING id
                """, Long.class, input.name().strip(), input.startsOn(), input.endsOn(),
                input.academicYearId(), input.startsOn(), input.endsOn());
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
