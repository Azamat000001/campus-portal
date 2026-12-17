package ru.campus.portal.service;

import java.io.Console;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@Profile("bootstrap & !demo")
public class AdminBootstrap {
    private final JdbcTemplate db;
    private final PasswordEncoder passwords;
    private final TransactionTemplate transaction;
    private final AuditService audit;

    public AdminBootstrap(JdbcTemplate db, PasswordEncoder passwords, TransactionTemplate transaction, AuditService audit) {
        this.db = db;
        this.passwords = passwords;
        this.transaction = transaction;
        this.audit = audit;
    }

    @EventListener
    public void provision(ApplicationReadyEvent event) {
        var context = event.getApplicationContext();
        Console terminal = System.console();
        if (terminal == null || !"-1".equals(context.getEnvironment().getProperty("server.port"))) {
            throw new IllegalStateException("Bootstrap requires an interactive console and server.port=-1");
        }
        String login = terminal.readLine("Admin username: ");
        char[] password = terminal.readPassword("New password: ");
        char[] repeat = null;
        try {
            repeat = terminal.readPassword("Repeat password: ");
            if (password == null || !Arrays.equals(password, repeat)) {
                throw new IllegalArgumentException("Passwords do not match");
            }
            create(login, password);
            terminal.printf("Administrator created.%n");
        } finally {
            if (password != null) Arrays.fill(password, '\0');
            if (repeat != null) Arrays.fill(repeat, '\0');
        }
        context.close();
    }

    void create(String login, char[] secret) {
        if (login == null || !login.matches("[a-z][a-z0-9._-]{3,79}"))
            throw new IllegalArgumentException("Invalid administrator username");
        String password = CharBuffer.wrap(secret).toString();
        if (password.codePointCount(0, password.length()) < 16 || password.isBlank()
                || password.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new IllegalArgumentException("Password must contain at least 16 characters and at most 72 bytes");
        String hash = passwords.encode(password);
        transaction.executeWithoutResult(status -> insert(login, hash));
    }

    void insert(String login, String hash) {
        db.execute("SET LOCAL lock_timeout = '5s'");
        db.execute("LOCK TABLE user_accounts IN SHARE ROW EXCLUSIVE MODE");
        Boolean occupied = db.queryForObject("""
            SELECT EXISTS(SELECT 1 FROM user_accounts WHERE role='ADMIN' OR lower(username)=?)
                OR EXISTS(SELECT 1 FROM audit_log WHERE action='ADMIN_BOOTSTRAPPED')
            """, Boolean.class, login);
        if (!Boolean.FALSE.equals(occupied)) throw new IllegalStateException("Bootstrap unavailable");
        Long id = db.queryForObject("""
            INSERT INTO user_accounts(username,password_hash,role) VALUES (?,?,'ADMIN') RETURNING id
            """, Long.class, login, hash);
        audit.record(null, "ADMIN_BOOTSTRAPPED", "USER_ACCOUNT", id, null, null);
    }
}
