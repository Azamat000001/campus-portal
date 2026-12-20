package ru.campus.portal.service;

import ru.campus.portal.exception.ConflictException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.repository.PaymentRepository;

@Service
public class PaymentService {
    private final PaymentRepository payments;
    private final AuditService audit;

    public PaymentService(PaymentRepository payments, AuditService audit) {
        this.payments = payments;
        this.audit = audit;
    }

    public List<Map<String, Object>> history(long studentId, PortalUserDetails actor) {
        if (actor == null || (!"ADMIN".equals(actor.role())
                && !("STUDENT".equals(actor.role()) && studentId == actor.personId()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return payments.findHistory(studentId);
    }

    @Transactional
    public Map<String, Long> recordPayment(long studentId, String receipt, LocalDate paidOn,
                                           BigDecimal amount, PortalUserDetails actor) {
        if (actor == null || !"ADMIN".equals(actor.role())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        // The conditional UPDATE locks the row and prevents concurrent overpayment.
        if (payments.addToPaidIfCovered(studentId, amount) != 1) {
            throw new ConflictException( "Проверьте студента и остаток по контракту");
        }
        Long key = payments.insert(studentId, receipt.strip(), amount, paidOn, actor.id());
        audit.record(actor, "PAYMENT_RECORDED", "PAYMENT", key, null, Map.of("studentId", studentId, "amount", amount));
        return Map.of("id", key);
    }
}
