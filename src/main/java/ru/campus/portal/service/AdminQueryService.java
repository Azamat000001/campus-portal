package ru.campus.portal.service;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import ru.campus.portal.repository.AdminReportRepository;

@Service
public class AdminQueryService {
    private final AdminReportRepository reports;

    public AdminQueryService(AdminReportRepository reports) {
        this.reports = reports;
    }

    public Map<String, Object> finance() {
        Map<String, Object> totals = reports.findFinanceTotals();
        List<Map<String, Object>> debtors = reports.findDebtors();
        return Map.of("totals", totals, "debtors", debtors);
    }

    public List<Map<String, Object>> groups() {
        return reports.findGroups();
    }
}
