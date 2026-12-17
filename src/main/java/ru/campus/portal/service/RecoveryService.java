package ru.campus.portal.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class RecoveryService {
    private final JdbcTemplate db;
    private final PasswordEncoder passwords;
    private final AuditService audit;
    private final SecureRandom random = new SecureRandom();

    public RecoveryService(JdbcTemplate db, PasswordEncoder passwords, AuditService audit) {
        this.db = db;
        this.passwords = passwords;
        this.audit = audit;
    }

    @Transactional
    public String issue(long studentId, PortalUserDetails actor) {
        if (actor == null || !"ADMIN".equals(actor.role())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        int issued = db.update("""
                UPDATE user_accounts SET reset_digest=?, reset_expires_at=clock_timestamp()+interval '15 minutes'
                WHERE student_id=? AND role='STUDENT' AND enabled
                """, digest(token), studentId);
        if (issued != 1) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Активный студент не найден");
        audit.record(actor, "RECOVERY_ISSUED", "STUDENT", studentId, null, null);
        return token;
    }

    @Transactional
    public void consume(String token, String password) {
        if (password == null || password.isBlank() || password.length() < 12 ||
                password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Нужно от 12 символов до 72 байт UTF-8");
        }
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) throw invalid();
        String hash = digest(token);
        // Lock before BCrypt so invalid tokens cannot trigger expensive password hashing.
        var students = db.queryForList("""
                SELECT student_id FROM user_accounts WHERE reset_digest=? AND enabled
                AND role='STUDENT' AND reset_expires_at>clock_timestamp() FOR UPDATE
                """, Long.class, hash);
        if (students.isEmpty()) throw invalid();
        int changed = db.update("""
                UPDATE user_accounts SET password_hash=?, reset_digest=NULL, reset_expires_at=NULL
                WHERE reset_digest=? AND reset_expires_at>clock_timestamp()
                """, passwords.encode(password), hash);
        if (changed != 1) throw invalid();
        audit.record(null, "PASSWORD_RESET", "STUDENT", students.get(0), null, null);
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ссылка недействительна или истекла");
    }

    private static String digest(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
