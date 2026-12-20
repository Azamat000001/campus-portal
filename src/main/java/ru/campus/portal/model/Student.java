package ru.campus.portal.model;

import java.math.BigDecimal;

public record Student(Long id, String fullName, String groupName, String email, BigDecimal contractTotal, BigDecimal contractPaid, String login, boolean enabled) {
    public BigDecimal getDebt() { return contractTotal.subtract(contractPaid); }
    @Override public String toString() { return "Student[id=" + id + "]"; }
}
