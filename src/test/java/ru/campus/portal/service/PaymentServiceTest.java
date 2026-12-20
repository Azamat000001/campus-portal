package ru.campus.portal.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.repository.PaymentRepository;

class PaymentServiceTest {
    private final PaymentRepository repository = mock(PaymentRepository.class);
    private final AuditService audit = mock(AuditService.class);
    private final PaymentService service = new PaymentService(repository, audit);
    private final PortalUserDetails admin = user("ADMIN", 1);
    private final PortalUserDetails student = user("STUDENT", 7);
    private final BigDecimal amount = new BigDecimal("25.50");
    private final LocalDate date = LocalDate.of(2026, 1, 10);

    private static PortalUserDetails user(String role, long personId) {
        return new PortalUserDetails(11, "test", "unused", role, personId, "Test", null, true);
    }

    @Test void historyIsRestrictedToOwnerOrAdmin() {
        var history = List.<Map<String, Object>>of(Map.of("paid", amount));
        when(repository.findHistory(7)).thenReturn(history);
        assertSame(history, service.history(7, student));
        assertSame(history, service.history(7, admin));
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> service.history(8, student)).getStatusCode().value());
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> service.history(7, user("TEACHER", 7))).getStatusCode().value());
        verify(repository, times(2)).findHistory(7);
        verifyNoInteractions(audit);
    }

    @Test void onlyAdminCanRecordPayment() {
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> service.recordPayment(7, "receipt", date, amount, student)).getStatusCode().value());
        verifyNoInteractions(repository, audit);
    }

    @Test void insufficientBalanceDoesNotInsertOrAudit() {
        when(repository.addToPaidIfCovered(7, amount)).thenReturn(0);
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.recordPayment(7, "receipt", date, amount, admin)).getStatusCode().value());
        verify(repository).addToPaidIfCovered(7, amount);
        verifyNoMoreInteractions(repository);
        verifyNoInteractions(audit);
    }

    @Test void recordsAndAuditsPayment() {
        when(repository.addToPaidIfCovered(7, amount)).thenReturn(1);
        when(repository.insert(7, "receipt", amount, date, admin.id())).thenReturn(42L);
        assertEquals(Map.of("id", 42L), service.recordPayment(7, " receipt ", date, amount, admin));
        var order = inOrder(repository, audit);
        order.verify(repository).addToPaidIfCovered(7, amount);
        order.verify(repository).insert(7, "receipt", amount, date, admin.id());
        order.verify(audit).record(admin, "PAYMENT_RECORDED", "PAYMENT", 42L, null,
                Map.of("studentId", 7L, "amount", amount));
    }

    @Test void auditFailurePropagatesToTransaction() {
        when(repository.addToPaidIfCovered(7, amount)).thenReturn(1);
        when(repository.insert(7, "receipt", amount, date, admin.id())).thenReturn(42L);
        doThrow(new IllegalStateException("audit failed")).when(audit)
                .record(eq(admin), eq("PAYMENT_RECORDED"), eq("PAYMENT"), eq(42L), isNull(), any());
        assertThrows(IllegalStateException.class,
                () -> service.recordPayment(7, "receipt", date, amount, admin));
    }
}
