package ru.campus.portal.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.controller.CalendarExportController;
import ru.campus.portal.model.CalendarEvent;
import ru.campus.portal.model.PortalUserDetails;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CalendarExportServiceTest {
    private final ScheduleService schedule = mock(ScheduleService.class);
    private final CalendarExportController controller = new CalendarExportController(new CalendarExportService(schedule));
    private final LocalDate date = LocalDate.of(2026,12,14);

    private PortalUserDetails user(String role) {
        return new PortalUserDetails(1,"test","x",role,7,"Test",null,true);
    }

    private CalendarEvent event(long id, String title, String status) {
        return new CalendarEvent(id, 1, title, "Teacher", "A", 1, date, LocalTime.of(9,0),
                LocalTime.of(10,30), "A,2;B\\C", status, null);
    }

    @ParameterizedTest
    @ValueSource(strings={"STUDENT","TEACHER"})
    void exportsOwnWeekOnly(String role) {
        var actor = user(role);
        String title = "Физика 📚".repeat(20);
        when(schedule.week(actor,date,null)).thenReturn(List.of(event(10,title + "\r\nX:1","MOVED"),
                event(20,"Excluded","CANCELLED")));
        var response = controller.week(date,actor);
        assertEquals("no-store", response.getHeaders().getCacheControl());
        String raw = new String(response.getBody(),UTF_8);
        assertTrue(raw.endsWith("END:VCALENDAR\r\n"));
        for (String line : raw.split("\r\n")) assertTrue(line.getBytes(UTF_8).length <= 75);
        String content = raw.replace("\r\n ", "");
        assertTrue(content.contains("SUMMARY:" + title + "\\nX:1\r\n"));
        assertTrue(content.contains("LOCATION:A\\,2\\;B\\\\C\r\n"));
        assertTrue(content.contains("UID:10-2026-12-14@campus-portal.local\r\n"));
        assertTrue(content.contains("DTSTART:20261214T030000Z\r\nDTEND:20261214T043000Z"));
        assertFalse(content.contains("Excluded"));
        verify(schedule).week(actor,date,null);
    }

    @Test void rejectsAdminOrMissingPrincipal() {
        assertEquals(403, assertThrows(ResponseStatusException.class, () -> controller.week(date,user("ADMIN"))).getStatusCode().value());
        assertEquals(403, assertThrows(ResponseStatusException.class, () -> controller.week(date,null)).getStatusCode().value());
        verifyNoInteractions(schedule);
    }
}
