package ru.campus.portal.repository;

import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAccountRepository implements AccountRepository {
    private final JdbcTemplate db;

    public JdbcAccountRepository(JdbcTemplate db) {
        this.db = db;
    }

    @Override
    public Optional<AccountData> findByUsername(String username) {
        return db.query("""
                SELECT a.id, a.username, a.password_hash, a.role, a.enabled, a.session_version,
                       COALESCE(s.id, t.id, 0) AS person_id,
                       COALESCE(s.full_name, t.full_name, 'Администратор') AS full_name,
                       COALESCE(s.group_name, '') AS group_name
                FROM user_accounts a
                LEFT JOIN students s ON s.id = a.student_id
                LEFT JOIN teachers t ON t.id = a.teacher_id
                WHERE lower(a.username) = lower(?)
                """, rs -> {
            if (!rs.next()) return Optional.empty();
            return Optional.of(new AccountData(rs.getLong("id"), rs.getString("username"),
                    rs.getString("password_hash"), rs.getString("role"), rs.getLong("person_id"),
                    rs.getString("full_name"), rs.getString("group_name"), rs.getBoolean("enabled"),
                    rs.getLong("session_version")));
        }, username);
    }
}
