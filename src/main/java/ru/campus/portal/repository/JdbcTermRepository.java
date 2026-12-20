package ru.campus.portal.repository;

import java.util.*;
import java.time.*;
import java.math.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.campus.portal.service.TermService.Year;
import ru.campus.portal.service.TermService.Semester;

@Repository
public class JdbcTermRepository implements TermRepository {
    private final JdbcTemplate db;
    public JdbcTermRepository(JdbcTemplate db) { this.db = db; }

    @Override
    public List<Year> years() {
        return db.query("SELECT id,name,starts_on,ends_on FROM academic_years ORDER BY starts_on DESC,id", (rs, i) -> new Year(rs.getLong(1), rs.getString(2), rs.getObject(3, LocalDate.class),
                        rs.getObject(4, LocalDate.class)));
    }

    @Override
    public List<Semester> semesters() {
        return db.query("SELECT id,name,starts_on,ends_on,academic_year_id FROM semesters ORDER BY starts_on DESC,id", (rs, i) -> new Semester(rs.getLong(1), rs.getString(2), rs.getObject(3, LocalDate.class),
                        rs.getObject(4, LocalDate.class), rs.getLong(5)));
    }

    @Override
    public Long createYear(String name, LocalDate start, LocalDate end) {
        return db.queryForObject("INSERT INTO academic_years(name,starts_on,ends_on) VALUES (?,?,?) RETURNING id", Long.class, name, start, end);
    }

    @Override
    public List<Long> createSemester(String name, LocalDate start, LocalDate end, long year) {
        return db.queryForList("""
                INSERT INTO semesters(academic_year_id,year_starts_on,year_ends_on,name,starts_on,ends_on)
                SELECT id,starts_on,ends_on,?,?,? FROM academic_years
                WHERE id=? AND starts_on<=? AND ends_on>=? RETURNING id
                """, Long.class, name, start, end, year, start, end);
    }
}
