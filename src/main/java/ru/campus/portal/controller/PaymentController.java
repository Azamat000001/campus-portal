package ru.campus.portal.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.PaymentService;

@RestController
@RequestMapping("/api/students/{id}/payments")
public class PaymentController {
    private final PaymentService payments;
    public PaymentController(PaymentService payments) {
        this.payments = payments;
    }

    public record Payment(@NotBlank @Size(max=80) String receipt, @NotNull @PastOrPresent LocalDate paidOn,
                          @NotNull @Positive @Digits(integer=10,fraction=2) BigDecimal amount) {}

    @GetMapping
    public List<Map<String,Object>> list(@PathVariable long id, @AuthenticationPrincipal PortalUserDetails actor) {
        return payments.history(id, actor);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Long> recordPayment(@PathVariable long id, @Valid @RequestBody Payment payment,
                                         @AuthenticationPrincipal PortalUserDetails actor) {
        return payments.recordPayment(id, payment.receipt(), payment.paidOn(), payment.amount(), actor);
    }
}
