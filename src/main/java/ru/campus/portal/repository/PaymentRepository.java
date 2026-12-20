package ru.campus.portal.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface PaymentRepository {
    List<Map<String, Object>> findHistory(long studentId);

    int addToPaidIfCovered(long studentId, BigDecimal amount);

    Long insert(long studentId, String receipt, BigDecimal amount, LocalDate paidOn, long recordedBy);
}
