package ru.campus.portal.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AttendanceServiceTest {
    private final JdbcTemplate db = mock(JdbcTemplate.class);
    private final AttendanceService service = new AttendanceService(db, null, null);
    private final AttendanceService.Entry mark = new AttendanceService.Entry(1, "PRESENT", "");
    private final LocalDate monday = LocalDate.of(2025, 1, 6);
    private final PortalUserDetails teacher = new PortalUserDetails(4,"t","x","TEACHER",2,"T","",true);

    @Test void rejectsDuplicateStudentsAndOversizedNotes() {
        assertThrows(ResponseStatusException.class, () -> AttendanceService.validateEntries(List.of(mark, mark)));
        assertThrows(ResponseStatusException.class, () -> AttendanceService.validateEntries(
                List.of(new AttendanceService.Entry(1, "LATE", "x".repeat(501)))));
    }

    @Test void cancelledLessonCannotBeMarked() {
        when(db.queryForList(contains("FROM schedule s"), eq(3L), eq(2L)))
                .thenReturn(List.of(Map.of("day_of_week", 1)));
        when(db.queryForList(contains("FROM schedule_overrides"), eq(3L), eq(monday)))
                .thenReturn(List.of(Map.of("status", "CANCELLED")));
        var ex = assertThrows(ResponseStatusException.class,
                () -> service.save(2, 3, monday, List.of(mark), teacher));
        assertEquals(409, ex.getStatusCode().value());
    }

    @Test void wrongWeekdayRejectsRoster() {
        when(db.queryForList(contains("FROM schedule s"), eq(3L), eq(2L)))
                .thenReturn(List.of(Map.of("day_of_week", 2)));
        var ex = assertThrows(ResponseStatusException.class, () -> service.roster(2, 3, monday));
        assertEquals(409, ex.getStatusCode().value());
    }
}
