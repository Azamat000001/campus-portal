package ru.campus.portal.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import ru.campus.portal.repository.AdminReportRepository;

class AdminQueryServiceTest {
    private final AdminReportRepository reports = mock(AdminReportRepository.class);
    private final AdminQueryService service = new AdminQueryService(reports);

    @Test void combinesTotalsAndDebtorsWithoutChangingValues() {
        var totals = Map.<String, Object>of("contractTotal", 100, "paidTotal", 25);
        var debtors = List.<Map<String, Object>>of(Map.of("id", 7, "debt", 75));
        when(reports.findFinanceTotals()).thenReturn(totals);
        when(reports.findDebtors()).thenReturn(debtors);
        assertEquals(Map.of("totals", totals, "debtors", debtors), service.finance());
    }

    @Test void returnsGroupsFromRepository() {
        var groups = List.<Map<String, Object>>of(Map.of("id", 1, "groupName", "G"));
        when(reports.findGroups()).thenReturn(groups);
        assertSame(groups, service.groups());
    }
}
