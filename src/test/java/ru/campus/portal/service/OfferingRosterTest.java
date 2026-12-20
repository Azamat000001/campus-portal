package ru.campus.portal.service;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.repository.OfferingRepository;
import ru.campus.portal.repository.OfferingRepository.RosterRow;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OfferingRosterTest {
    @Test void groupsAssessmentsByEnrollmentWithoutChangingTheResponse() {
        var repository = mock(OfferingRepository.class);
        var service = new OfferingService(repository, mock(AuditService.class));
        var teacher = new PortalUserDetails(1, "test", "unused", "TEACHER", 2, "Test", null, true);
        when(repository.roster(3, "TEACHER", 2)).thenReturn(List.of(
                new RosterRow(4L, 5, "Student A", "Exam", BigDecimal.TEN),
                new RosterRow(4L, 5, "Student A", "Quiz", BigDecimal.ONE),
                new RosterRow(6L, 7, "Student B", null, null)));
        var roster = service.roster(3, teacher);
        assertEquals(2, roster.size());
        assertEquals(2, roster.get(0).grades().size());
        assertTrue(roster.get(1).grades().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> roster.get(0).grades().clear());
    }
}
