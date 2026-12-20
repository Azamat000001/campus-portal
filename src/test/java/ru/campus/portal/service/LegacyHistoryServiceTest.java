package ru.campus.portal.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LegacyHistoryServiceTest {
    private final JdbcTemplate db = mock(JdbcTemplate.class);
    private final AuditService audit = mock(AuditService.class);
    private final LegacyHistoryService service = new LegacyHistoryService(new ru.campus.portal.repository.JdbcLegacyHistoryRepository(db),audit);
    private final PortalUserDetails admin = actor("ADMIN",true);
    private final LocalDate day = LocalDate.of(2026,4,1);
    private final LegacyHistoryService.Confirmation confirmed = request(true);

    private PortalUserDetails actor(String role, boolean enabled) {
        return new PortalUserDetails(7,"login","hash",role,9,"Test",null,enabled);
    }

    private LegacyHistoryService.Confirmation request(boolean yes) {
        return new LegacyHistoryService.Confirmation(1,2,3,4,"Exam",BigDecimal.TEN,day,yes);
    }

    @Test void restrictsBothOperationsBeforeReadingData() {
        for (var user : List.of(actor("ADMIN",false),actor("TEACHER",true),actor("STUDENT",true))) {
            assertEquals(403,assertThrows(ResponseStatusException.class,()->service.review(3,user)).getStatusCode().value());
            assertEquals(403,assertThrows(ResponseStatusException.class,()->service.confirm(confirmed,user)).getStatusCode().value());
        }
        assertEquals(400,assertThrows(ResponseStatusException.class,()->service.confirm(request(false),admin)).getStatusCode().value());
        verifyNoInteractions(db,audit);
    }

    @Test void staleOrConflictingRequestDoesNotRecordConfirmation() {
        assertEquals(409,assertThrows(ResponseStatusException.class,()->service.confirm(confirmed,admin)).getStatusCode().value());
        verifyNoInteractions(audit);
    }

    @Test void matchesEntireReviewedSnapshotAndAuditsNewGrade() {
        when(db.queryForList(contains("FOR UPDATE OF g"),eq(Long.class),eq(1L),eq(2L),eq(3L),
                eq(4L),eq("Exam"),eq(BigDecimal.TEN),eq(day))).thenReturn(List.of(99L));
        assertEquals(new LegacyHistoryService.Mapping(1,99),service.confirm(confirmed,admin));
        verify(db).update(contains("INSERT INTO legacy_grade_mappings"),eq(1L),eq(99L),
                eq(7L),eq(BigDecimal.TEN),eq("Exam"),eq(day));
        verify(audit).record(admin,"LEGACY_GRADE_CONFIRMED","OFFERING_GRADE",99L,null,confirmed);
    }
}
