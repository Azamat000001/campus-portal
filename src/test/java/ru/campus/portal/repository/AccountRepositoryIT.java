package ru.campus.portal.repository;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;
import ru.campus.portal.service.AccountService;

// Explicitly run with -Dtest=AccountRepositoryIT (or include it in the full verify test selection).
// Missing configuration fails the test. All fixture changes are rolled back.
class AccountRepositoryIT {
    private static JdbcTemplate db;
    private static TransactionTemplate transactions;
    private static AccountService accounts;
    private static final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder(4);

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalStateException("Required environment variable: " + name);
        return value;
    }

    @BeforeAll static void connect() {
        String url = required("ACCOUNT_TEST_DB_URL");
        if (!url.matches("jdbc:postgresql://127[.]0[.]0[.]1:[0-9]+/campus_portal_account_test"))
            throw new IllegalArgumentException("Only the dedicated loopback account test database is allowed");
        var source = new DriverManagerDataSource(url, required("ACCOUNT_TEST_DB_USERNAME"), required("ACCOUNT_TEST_DB_PASSWORD"));
        db = new JdbcTemplate(source);
        assertEquals("campus_portal_account_test", db.queryForObject("SELECT current_database()", String.class));
        transactions = new TransactionTemplate(new DataSourceTransactionManager(source));
        accounts = new AccountService(new JdbcAccountRepository(db));
    }

    private DaoAuthenticationProvider provider() {
        var provider = new DaoAuthenticationProvider(accounts);
        provider.setPasswordEncoder(passwords);
        return provider;
    }

    private static UsernamePasswordAuthenticationToken login(String username, String password) {
        return UsernamePasswordAuthenticationToken.unauthenticated(username, password);
    }

    @Test void authenticatesAllRolesAndRejectsWrongPassword() {
        transactions.executeWithoutResult(tx -> {
            tx.setRollbackOnly();
            for (String role : new String[]{"STUDENT", "TEACHER", "ADMIN"}) {
                String username = db.queryForObject("SELECT username FROM user_accounts WHERE role=? ORDER BY id LIMIT 1", String.class, role);
                assertNotNull(username);
                db.update("UPDATE user_accounts SET password_hash=?, enabled=true WHERE username=?", passwords.encode("test-password"), username);
                var auth = provider().authenticate(login(username.toUpperCase(Locale.ROOT), "test-password"));
                assertTrue(auth.isAuthenticated());
                assertEquals("ROLE_" + role, auth.getAuthorities().iterator().next().getAuthority());
                assertThrows(BadCredentialsException.class, () -> provider().authenticate(login(username, "wrong")));
            }
            assertThrows(BadCredentialsException.class, () -> provider().authenticate(login(UUID.randomUUID().toString(), "wrong")));
        });
    }

    @Test void disabledAndSessionVersionAreLoadedFromPostgres() {
        transactions.executeWithoutResult(tx -> {
            tx.setRollbackOnly();
            String username = db.queryForObject("SELECT username FROM user_accounts WHERE role='STUDENT' ORDER BY id LIMIT 1", String.class);
            long version = accounts.loadUserByUsername(username).sessionVersion();
            db.update("UPDATE user_accounts SET enabled=false, session_version=session_version+1 WHERE username=?", username);
            var disabled = accounts.loadUserByUsername(username);
            assertFalse(disabled.enabled());
            assertEquals(version + 1, disabled.sessionVersion());
            assertThrows(DisabledException.class, () -> provider().authenticate(login(username, "any")));
        });
    }
}
