package ru.campus.portal.repository;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.util.HashSet;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import ru.campus.portal.service.AdminQueryService;

// Run only against a separately provisioned, migrated local test database.
@EnabledIfEnvironmentVariable(named = "ADMIN_REPORT_TEST_URL", matches = ".+")
class JdbcAdminReportRepositoryTest {
    private static JdbcTemplate db;
    private static AdminQueryService service;

    @BeforeAll static void connect() {
        String url = System.getenv("ADMIN_REPORT_TEST_URL");
        if (!url.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/campus_portal_admin_test"))
            throw new IllegalArgumentException("A dedicated loopback admin test database is required");
        var source = new DriverManagerDataSource(url, System.getenv().getOrDefault("ADMIN_REPORT_TEST_USER", "postgres"),
                System.getenv().getOrDefault("ADMIN_REPORT_TEST_PASSWORD", ""));
        db = new JdbcTemplate(source);
        assertEquals("campus_portal_admin_test", db.queryForObject("SELECT current_database()", String.class));
        service = new AdminQueryService(new JdbcAdminReportRepository(db));
    }

    @Test void financeMatchesPostgresTotalsAndDebtors() {
        var report = service.finance();
        @SuppressWarnings("unchecked")
        var totals = (java.util.Map<String, Object>) report.get("totals");
        var expected = db.queryForMap("SELECT COALESCE(sum(contract_total),0) AS total, COALESCE(sum(contract_paid),0) AS paid FROM students");
        assertEquals(0, new BigDecimal(expected.get("total").toString()).compareTo(new BigDecimal(totals.get("contractTotal").toString())));
        assertEquals(0, new BigDecimal(expected.get("paid").toString()).compareTo(new BigDecimal(totals.get("paidTotal").toString())));
        @SuppressWarnings("unchecked")
        var debtors = (java.util.List<java.util.Map<String, Object>>) report.get("debtors");
        var ids = new HashSet<>(db.queryForList("SELECT id FROM students WHERE contract_total>contract_paid", Long.class));
        var actual = new HashSet<Long>();
        BigDecimal previous = null;
        for (var debtor : debtors) {
            actual.add(((Number) debtor.get("id")).longValue());
            var debt = new BigDecimal(debtor.get("debt").toString());
            if (previous != null) assertTrue(previous.compareTo(debt) >= 0);
            previous = debt;
        }
        assertEquals(ids, actual);
    }

    @Test void groupsMatchDatabaseOrderAndColumns() {
        var groups = service.groups();
        assertFalse(groups.isEmpty(), "Use a seeded local test database");
        assertEquals(db.queryForList("SELECT id FROM student_groups ORDER BY admission_year,group_number", Long.class),
                groups.stream().map(g -> ((Number) g.get("id")).longValue()).toList());
        assertTrue(groups.get(0).keySet().containsAll(java.util.List.of(
                "id", "groupName", "programName", "admissionYear", "groupNumber", "requiredCredits", "active")));
    }
}
