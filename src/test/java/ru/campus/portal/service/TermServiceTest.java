package ru.campus.portal.service;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.controller.TermController;
import ru.campus.portal.model.PortalUserDetails;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TermServiceTest {
    private final JdbcTemplate db = mock(JdbcTemplate.class);
    private final AuditService audit = mock(AuditService.class);
    private final TermService service = new TermService(new ru.campus.portal.repository.JdbcTermRepository(db),audit);
    private final PortalUserDetails admin = new PortalUserDetails(1,"test","x","ADMIN",0,"Test",null,true);
    private final LocalDate start = LocalDate.of(2026,9,1);
    private final LocalDate end = LocalDate.of(2026,12,31);

    @Test void teacherCannotReadOrWrite() {
        var controller = new TermController(service);
        var teacher = new PortalUserDetails(2,"teacher","x","TEACHER",3,"Teacher",null,true);
        assertThrows(ResponseStatusException.class, () -> controller.list(teacher));
        assertThrows(ResponseStatusException.class, () -> controller.year(new TermService.YearInput("Y",start,end),teacher));
        assertThrows(ResponseStatusException.class, () -> controller.semester(new TermService.SemesterInput("S",start,end,1),teacher));
        verifyNoInteractions(db,audit);
    }

    @Test void invalidDateRangeDoesNotWrite() {
        assertThrows(ResponseStatusException.class, () -> service.createYear(new TermService.YearInput("Y",end,start),admin));
        assertThrows(ResponseStatusException.class, () -> service.createSemester(new TermService.SemesterInput("S",start,start,1),admin));
        verifyNoInteractions(db,audit);
    }

    @Test void noMatchingYearIsRejectedWithoutAudit() {
        var input = new TermService.SemesterInput("S",start,end,1);
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> service.createSemester(input,admin)).getStatusCode().value());
        verifyNoInteractions(audit);
    }

    @Test void semesterUsesYearBoundsAndAuditsCreatedIdentifier() {
        var input = new TermService.SemesterInput(" S ",start,end,1);
        when(db.queryForList(contains("starts_on<=? AND ends_on>=?"),eq(Long.class),eq("S"),eq(start),
                eq(end),eq(1L),eq(start),eq(end))).thenReturn(List.of(8L));
        assertEquals(8L,service.createSemester(input,admin));
        verify(audit).record(admin,"SEMESTER_CREATED","SEMESTER",8L,null,input);
    }
}
