package ru.campus.portal.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;

class RecoveryServiceTest {
    final JdbcTemplate db = mock(JdbcTemplate.class);
    final PasswordEncoder passwords = mock(PasswordEncoder.class);
    final AuditService audit = mock(AuditService.class);
    final RecoveryService service = new RecoveryService(new ru.campus.portal.repository.JdbcRecoveryRepository(db), passwords, audit);

    @Test void studentCannotIssue() {
        var student = new PortalUserDetails(1,"student","x","STUDENT",1,"Student",null,true);
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> service.issue(1,student)).getStatusCode().value());
        verifyNoInteractions(db, passwords, audit);
    }

    @Test void missingOrExpiredDigestSkipsBcrypt() {
        assertThrows(ResponseStatusException.class, () -> service.consume("a".repeat(43),"new-password-test"));
        verifyNoInteractions(passwords,audit);
    }

    @Test void validatesBcryptByteLimit() {
        assertThrows(ResponseStatusException.class, () -> service.consume("a".repeat(43),"я".repeat(37)));
        assertThrows(ResponseStatusException.class, () -> service.consume("a".repeat(43),"short"));
        verifyNoInteractions(db,passwords,audit);
    }

    @Test void successfulResetClearsDigestAndAuditsWithoutCredentials() {
        when(db.queryForList(contains("FOR UPDATE"), eq(Long.class), anyString())).thenReturn(List.of(7L));
        when(passwords.encode("new-password-test")).thenReturn("encoded");
        when(db.update(contains("reset_digest=NULL"),eq("encoded"),anyString())).thenReturn(1);
        service.consume("a".repeat(43),"new-password-test");
        verify(audit).record(null,"PASSWORD_RESET","STUDENT",7L,null,null);
    }
}
