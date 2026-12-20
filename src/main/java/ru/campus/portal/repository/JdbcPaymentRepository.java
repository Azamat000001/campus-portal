package ru.campus.portal.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcPaymentRepository implements PaymentRepository {
    private final JdbcTemplate db;

    public JdbcPaymentRepository(JdbcTemplate db) {
        this.db = db;
    }

    @Override
    public List<Map<String, Object>> findHistory(long studentId) {
        return db.queryForList("""
            SELECT s.contract_total AS total,s.contract_paid AS paid,p.amount,p.receipt,p.paid_on AS "paidOn",
                   s.contract_paid - COALESCE(sum(p.amount) OVER (),0) AS opening
            FROM students s LEFT JOIN contract_payments p ON p.student_id=s.id WHERE s.id=?
            ORDER BY p.paid_on DESC,p.id DESC
            """, studentId);
    }

    @Override
    public int addToPaidIfCovered(long studentId, BigDecimal amount) {
        return db.update("""
            UPDATE students SET contract_paid=contract_paid+?
            WHERE id=? AND contract_total-contract_paid>=?
            """, amount, studentId, amount);
    }

    @Override
    public Long insert(long studentId, String receipt, BigDecimal amount, LocalDate paidOn, long recordedBy) {
        return db.queryForObject("""
            INSERT INTO contract_payments(student_id,receipt,amount,paid_on,recorded_by)
            VALUES (?,?,?,?,?) RETURNING id
            """, Long.class, studentId, receipt, amount, paidOn, recordedBy);
    }
}
