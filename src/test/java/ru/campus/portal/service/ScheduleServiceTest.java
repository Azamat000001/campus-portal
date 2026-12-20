package ru.campus.portal.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.repository.ScheduleRepository;

class ScheduleServiceTest {
    private final ScheduleRepository repository = mock(ScheduleRepository.class);
    private final AuditService audit = mock(AuditService.class);
    private final NotificationService notifications = mock(NotificationService.class);
    private final ScheduleService service = new ScheduleService(repository, audit, notifications);
    private final PortalUserDetails admin = new PortalUserDetails(1, "test", "unused", "ADMIN", 0, "Test", null, true);
    private final LocalTime start = LocalTime.of(9, 0), end = start.plusHours(1);
    private final ScheduleService.PatternRequest request = new ScheduleService.PatternRequest(2, "G", 1, start, end, "R");

    @Test void weekNormalizesMondayAndBlankGroup() {
        service.week(admin, LocalDate.of(2026, 12, 23), " ");
        verify(repository).week(LocalDate.of(2026, 12, 21), "ADMIN", 0, null);
    }

    @Test void createLocksBeforeWritingAndRejectsConflictsBeforeAudit() {
        when(repository.groupExists("G")).thenReturn(true);
        when(repository.courseExists(2)).thenReturn(true);
        when(repository.insertPattern(2, 1, start, end, "R", "G", null)).thenReturn(1L);
        when(repository.slots(1)).thenReturn(List.of(
                new ScheduleRepository.SlotRow(1, 3, "G", "R", start, end, LocalDate.MIN, LocalDate.MAX),
                new ScheduleRepository.SlotRow(2, 4, "G", "S", start, end, LocalDate.MIN, LocalDate.MAX)));
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> service.create(request, admin)).getStatusCode().value());
        var order = inOrder(repository);
        order.verify(repository).lockWrites();
        order.verify(repository).insertPattern(2, 1, start, end, "R", "G", null);
        verifyNoInteractions(audit, notifications);
        verify(repository, never()).effectiveConflict(anyLong(), any());
    }

    @Test void updateRejectsHistoryBeforeWriting() {
        when(repository.patternForUpdate(1)).thenReturn(List.of(Map.of("course_id", 2L)));
        when(repository.hasHistory(1)).thenReturn(true);
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> service.update(1, request, admin)).getStatusCode().value());
        verify(repository, never()).updatePattern(anyLong(), anyLong(), anyInt(), any(), any(), anyString(), anyString());
        verifyNoInteractions(audit, notifications);
    }

    @Test void invalidTransferDoesNotWrite() {
        when(repository.patternForUpdate(1)).thenReturn(List.of(Map.of("course_id", 2L, "day_of_week", 1)));
        var invalid = new ScheduleService.OverrideRequest(LocalDate.of(2026, 12, 21), "MOVED", end, start, "R", "", null, null);
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> service.override(1, invalid, admin)).getStatusCode().value());
        verify(repository, never()).overrides(anyLong(), any());
        verifyNoInteractions(audit, notifications);
    }
}
