package ru.campus.portal.service;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminBootstrapTest {
    private final JdbcTemplate db = mock(JdbcTemplate.class);
    private final AuditService audit = mock(AuditService.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final AdminBootstrap bootstrap = new AdminBootstrap(db, encoder,
            new TransactionTemplate(mock(PlatformTransactionManager.class)), audit);

    @Test void rejectsBadInputBeforeDatabaseAccess() {
        assertThrows(IllegalArgumentException.class, () -> bootstrap.create("invalid login", new char[20]));
        assertThrows(IllegalArgumentException.class, () -> bootstrap.create("operator", new char[5]));
        assertThrows(IllegalArgumentException.class, () -> bootstrap.create("operator", "я".repeat(37).toCharArray()));
        verifyNoInteractions(db, audit);
    }

    @Test void refusesSecondAdministratorUnderLock() {
        when(db.queryForObject(anyString(), eq(Boolean.class), eq("operator"))).thenReturn(true);
        assertThrows(IllegalStateException.class, () -> bootstrap.create("operator", UUID.randomUUID().toString().toCharArray()));
        var order = inOrder(db);
        order.verify(db).execute(startsWith("LOCK TABLE user_accounts"));
        order.verify(db).queryForObject(anyString(), eq(Boolean.class), eq("operator"));
        order.verifyNoMoreInteractions();
        verifyNoInteractions(audit);
    }

    @Test void writesOnlyBcryptAndAuditsId() {
        String secret = UUID.randomUUID().toString();
        when(db.queryForObject(anyString(), eq(Boolean.class), eq("operator"))).thenReturn(false);
        when(db.queryForObject(anyString(), eq(Long.class), eq("operator"), anyString())).thenReturn(42L);
        bootstrap.create("operator", secret.toCharArray());
        verify(db).queryForObject(contains("INSERT INTO user_accounts"), eq(Long.class), eq("operator"),
                argThat((String hash) -> encoder.matches(secret, hash)));
        verify(audit).record(null, "ADMIN_BOOTSTRAPPED", "USER_ACCOUNT", 42L, null, null);
    }
}
