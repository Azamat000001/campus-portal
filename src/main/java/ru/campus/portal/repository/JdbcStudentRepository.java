package ru.campus.portal.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.sql.ResultSet;
import java.sql.SQLException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.campus.portal.model.Student;

@Repository
public class JdbcStudentRepository implements StudentRepository {
    private final JdbcTemplate db;

    public JdbcStudentRepository(JdbcTemplate db) {
        this.db = db;
    }

    @Override public List<Map<String,Object>> debtorsForReminder() {
        return db.queryForList("SELECT id,contract_total-contract_paid AS debt FROM students WHERE contract_total>contract_paid");
    }

    @Override
    public List<Student> students() {
        return db.query("""
            SELECT s.*,a.username AS login,COALESCE(a.enabled,TRUE) AS enabled
            FROM students s
            LEFT JOIN user_accounts a ON a.student_id=s.id
            ORDER BY s.full_name
            """, JdbcStudentRepository::mapStudent);
    }

    @Override
    public Student student(long id) {
        return db.queryForObject("""
            SELECT s.*,a.username AS login,COALESCE(a.enabled,TRUE) AS enabled
            FROM students s
            LEFT JOIN user_accounts a ON a.student_id=s.id
            WHERE s.id=?
            """, JdbcStudentRepository::mapStudent, id);
    }

    @Override
    public Integer countStudents() {
        return db.queryForObject("""
            SELECT count(*)
            FROM students
            """,Integer.class);
    }

    @Override
    public BigDecimal totalDebt() {
        return db.queryForObject("""
            SELECT COALESCE(sum(contract_total-contract_paid),0)
            FROM students
            """,BigDecimal.class);
    }

    private static Student mapStudent(ResultSet rs, int row) throws SQLException {
        return new Student(rs.getLong("id"), rs.getString("full_name"), rs.getString("group_name"),
                rs.getString("email"), rs.getBigDecimal("contract_total"), rs.getBigDecimal("contract_paid"),
                rs.getString("login"), rs.getBoolean("enabled"));
    }
}
