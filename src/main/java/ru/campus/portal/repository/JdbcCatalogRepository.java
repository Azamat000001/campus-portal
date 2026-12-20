package ru.campus.portal.repository;

import java.util.*;
import java.time.*;
import java.math.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcCatalogRepository implements CatalogRepository {
    private final JdbcTemplate db;
    public JdbcCatalogRepository(JdbcTemplate db) { this.db = db; }

    @Override
    public List<Map<String,Object>> courses() {
        return db.queryForList("""
                SELECT id,title,teacher_id AS "teacherId",credits,capacity,description,active
                FROM courses ORDER BY active DESC,title,id
                """);
    }

    @Override
    public List<Map<String,Object>> lockCourse(long id) {
        return db.queryForList("SELECT active FROM courses WHERE id=? FOR UPDATE", id);
    }

    @Override
    public int setActive(boolean active, long id) {
        return db.update("UPDATE courses SET active=? WHERE id=?", active, id);
    }

    @Override
    public int updateFaculty(String name, long id) {
        return db.update("UPDATE faculties SET name=? WHERE id=?", name, id);
    }

    @Override
    public int updateDepartment(String name, Long parent, long id) {
        return db.update("UPDATE departments SET name=?,faculty_id=? WHERE id=? AND EXISTS (SELECT 1 FROM faculties WHERE id=?)", name, parent, id, parent);
    }

    @Override
    public int updateProgram(String name, Long parent, long id) {
        return db.update("UPDATE academic_programs SET name=?,department_id=? WHERE id=? AND EXISTS (SELECT 1 FROM departments WHERE id=?)", name, parent, id, parent);
    }

    @Override
    public int updateGroupProgramName(String name, long id) {
        return db.update("UPDATE student_groups SET program_name=? WHERE program_id=?", name, id);
    }

    @Override
    public List<Map<String,Object>> lockCatalogRow(String table, long id) {
        String sql = switch (table) {
            case "faculties" -> "SELECT * FROM faculties WHERE id=? FOR UPDATE";
            case "departments" -> "SELECT * FROM departments WHERE id=? FOR UPDATE";
            case "academic_programs" -> "SELECT * FROM academic_programs WHERE id=? FOR UPDATE";
            default -> throw new IllegalArgumentException("Invalid catalog table");
        };
        return db.queryForList(sql,id);
    }
}
