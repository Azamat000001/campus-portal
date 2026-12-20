package ru.campus.portal.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.AuditService;

@RestController
@RequestMapping("/api/students/{id}/payments")
public class PaymentController {
    private final JdbcTemplate db;
    private final AuditService audit;
    public PaymentController(JdbcTemplate db, AuditService audit) {
        this.db = db;
        this.audit = audit;
    }

    public record Payment(@NotBlank @Size(max=80) String receipt, @NotNull @PastOrPresent LocalDate paidOn,
                          @NotNull @Positive @Digits(integer=10,fraction=2) BigDecimal amount) {}

    @GetMapping
    public List<Map<String,Object>> list(@PathVariable long id, @AuthenticationPrincipal PortalUserDetails actor) {
        if (!"ADMIN".equals(actor.role()) && !("STUDENT".equals(actor.role()) && id==actor.personId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return db.queryForList("""
            SELECT s.contract_total AS total,s.contract_paid AS paid,p.amount,p.receipt,p.paid_on AS "paidOn",
                   s.contract_paid - COALESCE(sum(p.amount) OVER (),0) AS opening
            FROM students s LEFT JOIN contract_payments p ON p.student_id=s.id WHERE s.id=?
            ORDER BY p.paid_on DESC,p.id DESC
            """,id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Map<String,Long> recordPayment(@PathVariable long id, @Valid @RequestBody Payment payment,
                                         @AuthenticationPrincipal PortalUserDetails actor) {
        if (!"ADMIN".equals(actor.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        int rows=db.update("""
            UPDATE students SET contract_paid=contract_paid+?
            WHERE id=? AND contract_total-contract_paid>=?
            """,payment.amount(),id,payment.amount());
        if (rows!=1) throw new ResponseStatusException(HttpStatus.CONFLICT,"Проверьте студента и остаток по контракту");
        Long key=db.queryForObject("""
            INSERT INTO contract_payments(student_id,receipt,amount,paid_on,recorded_by)
            VALUES (?,?,?,?,?) RETURNING id
            """,Long.class,id,payment.receipt().strip(),payment.amount(),payment.paidOn(),actor.id());
        audit.record(actor,"PAYMENT_RECORDED","PAYMENT",key,null,Map.of("studentId",id,"amount",payment.amount()));
        return Map.of("id",key);
    }
}
