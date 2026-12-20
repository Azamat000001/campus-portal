package ru.campus.portal.repository;

import java.util.List;
import java.util.Map;

public interface AdminReportRepository {
    Map<String, Object> findFinanceTotals();
    List<Map<String, Object>> findDebtors();
    List<Map<String, Object>> findGroups();
}
