package ru.campus.portal.repository;

import java.util.*;
import java.time.*;
import java.math.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcStructureRepository implements StructureRepository {
    private final JdbcTemplate db;
    public JdbcStructureRepository(JdbcTemplate db) { this.db = db; }

    @Override
    public List<Map<String,Object>> faculties() {
        return db.queryForList("SELECT id,name FROM faculties ORDER BY name,id");
    }

    @Override
    public List<Map<String,Object>> departments() {
        return db.queryForList("SELECT id,name,faculty_id AS \"facultyId\" FROM departments ORDER BY name,id");
    }

    @Override
    public List<Map<String,Object>> programs() {
        return db.queryForList("SELECT id,name,department_id AS \"departmentId\" FROM academic_programs ORDER BY name,id");
    }

    @Override
    public List<Map<String,Object>> groups() {
        return db.queryForList("SELECT id,group_name AS name,program_id AS \"programId\" FROM student_groups WHERE active ORDER BY group_name");
    }

    @Override
    public List<Long> createFaculty(String name) {
        return db.queryForList("INSERT INTO faculties(name) VALUES (?) RETURNING id", Long.class, name);
    }

    @Override
    public List<Long> createDepartment(String name, Long parent) {
        return db.queryForList("INSERT INTO departments(name,faculty_id) SELECT ?,id FROM faculties WHERE id=? RETURNING id", Long.class, name, parent);
    }

    @Override
    public List<Long> createProgram(String name, Long parent) {
        return db.queryForList("INSERT INTO academic_programs(name,department_id) SELECT ?,id FROM departments WHERE id=? RETURNING id", Long.class, name, parent);
    }

    @Override
    public List<Map<String,Object>> lockGroup(long group) {
        return db.queryForList("SELECT program_id,program_name FROM student_groups WHERE id=? AND active FOR UPDATE", group);
    }

    @Override
    public int linkGroup(long program, long group) {
        return db.update("""
                UPDATE student_groups g SET program_id=p.id,program_name=p.name
                FROM academic_programs p WHERE p.id=? AND g.id=?
                """, program, group);
    }
}
