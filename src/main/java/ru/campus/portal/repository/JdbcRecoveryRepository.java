package ru.campus.portal.repository;

import java.util.*;
import java.time.*;
import java.math.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcRecoveryRepository implements RecoveryRepository {
    private final JdbcTemplate db;
    public JdbcRecoveryRepository(JdbcTemplate db) { this.db = db; }

    @Override
    public int issue(String digest, long student) {
        return db.update("""
                UPDATE user_accounts SET reset_digest=?, reset_expires_at=clock_timestamp()+interval '15 minutes'
                WHERE student_id=? AND role='STUDENT' AND enabled
                """, digest, student);
    }

    @Override
    public List<Long> lockToken(String digest) {
        return db.queryForList("""
                SELECT student_id FROM user_accounts WHERE reset_digest=? AND enabled
                AND role='STUDENT' AND reset_expires_at>clock_timestamp() FOR UPDATE
                """, Long.class, digest);
    }

    @Override
    public int consume(String hash, String digest) {
        return db.update("""
                UPDATE user_accounts SET password_hash=?, reset_digest=NULL, reset_expires_at=NULL
                WHERE reset_digest=? AND reset_expires_at>clock_timestamp()
                """, hash, digest);
    }
}
