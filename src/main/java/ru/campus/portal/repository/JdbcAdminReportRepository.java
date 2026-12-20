package ru.campus.portal.repository;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAdminReportRepository implements AdminReportRepository {
    private final JdbcTemplate db;

    public JdbcAdminReportRepository(JdbcTemplate db) {
        this.db = db;
    }

    @Override
    public Map<String, Object> findFinanceTotals() {
        return db.queryForMap("SELECT COALESCE(sum(contract_total),0) AS \"contractTotal\",COALESCE(sum(contract_paid),0) AS \"paidTotal\",COALESCE(sum(contract_total-contract_paid),0) AS \"debtTotal\",COALESCE(round(100.0*sum(contract_paid)/NULLIF(sum(contract_total),0),1),0) AS \"paidPercent\" FROM students");
    }

    @Override
    public List<Map<String, Object>> findDebtors() {
        return db.queryForList("SELECT id,full_name AS \"fullName\",group_name AS \"groupName\",contract_total AS \"contractTotal\",contract_paid AS \"contractPaid\",contract_total-contract_paid AS debt FROM students WHERE contract_total>contract_paid ORDER BY debt DESC");
    }

    @Override
    public List<Map<String, Object>> findGroups() {
        return db.queryForList("SELECT id,group_name AS \"groupName\",program_name AS \"programName\",admission_year AS \"admissionYear\",group_number AS \"groupNumber\",required_credits AS \"requiredCredits\",active FROM student_groups ORDER BY admission_year,group_number");
    }
}
