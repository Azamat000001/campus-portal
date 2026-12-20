package ru.campus.portal.repository;

import java.util.*;
import java.time.*;
import java.math.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAdminManagementRepository implements AdminManagementRepository {
    private final JdbcTemplate db;
    public JdbcAdminManagementRepository(JdbcTemplate db) { this.db = db; }

    @Override
    public Long createStudent(String name, Object groupName, String email, BigDecimal total, BigDecimal paid, Object year, Object groupNumber, int number, long group) {
        return db.queryForObject("INSERT INTO students(full_name,group_name,email,contract_total,contract_paid,admission_year,group_number,student_number,student_group_id) VALUES (?,?,?,?,?,?,?,?,?) RETURNING id", Long.class, name, groupName, email, total, paid, year, groupNumber, number, group);
    }

    @Override
    public int createStudentAccount(String login, String hash, long student) {
        return db.update("INSERT INTO user_accounts(username,password_hash,role,student_id) VALUES (?,?,'STUDENT',?)", login, hash, student);
    }

    @Override
    public int updateStudent(String name, Object groupName, String email, BigDecimal total, BigDecimal paid, Object year, Object groupNumber, int number, long group, long id) {
        return db.update("UPDATE students SET full_name=?,group_name=?,email=?,contract_total=?,contract_paid=?,admission_year=?,group_number=?,student_number=?,student_group_id=? WHERE id=?", name, groupName, email, total, paid, year, groupNumber, number, group, id);
    }

    @Override
    public int updateStudentLogin(String login, long student) {
        return db.update("UPDATE user_accounts SET username=? WHERE student_id=?", login, student);
    }

    @Override
    public Long createTeacher(String name, String email) {
        return db.queryForObject("INSERT INTO teachers(full_name,email) VALUES (?,?) RETURNING id", Long.class, name, email);
    }

    @Override
    public Integer usernameCount(String login) {
        return db.queryForObject("SELECT count(*) FROM user_accounts WHERE username=?", Integer.class, login);
    }

    @Override
    public int createTeacherAccount(String login, String hash, long teacher) {
        return db.update("INSERT INTO user_accounts(username,password_hash,role,teacher_id) VALUES (?,?,'TEACHER',?)", login, hash, teacher);
    }

    @Override
    public int updateTeacher(String name, String email, long id) {
        return db.update("UPDATE teachers SET full_name=?,email=? WHERE id=?", name, email, id);
    }

    @Override
    public Long createGroup(String name, String program, int year, int number, int credits) {
        return db.queryForObject("INSERT INTO student_groups(group_name,program_name,admission_year,group_number,required_credits) VALUES (?,?,?,?,?) RETURNING id", Long.class, name, program, year, number, credits);
    }

    @Override
    public int updateGroup(String name, String program, int year, int number, int credits, long id) {
        return db.update("UPDATE student_groups SET group_name=?,program_name=?,admission_year=?,group_number=?,required_credits=? WHERE id=?", name, program, year, number, credits, id);
    }

    @Override
    public int updateGroupStudents(String name, int year, int number, long group) {
        return db.update("UPDATE students SET group_name=?,admission_year=?,group_number=? WHERE student_group_id=?", name, year, number, group);
    }

    @Override
    public int renameGroupSchedule(String name, String oldName) {
        return db.update("UPDATE schedule SET group_name=? WHERE group_name=?", name, oldName);
    }

    @Override
    public List<Map<String,Object>> groupMembers(long group) {
        return db.queryForList("SELECT id,student_number FROM students WHERE student_group_id=? ORDER BY student_number", group);
    }

    @Override
    public int updateMemberLogin(String login, Object student) {
        return db.update("UPDATE user_accounts SET username=? WHERE student_id=?", login, student);
    }

    @Override
    public int moveStudent(Object groupName, Object year, Object groupNumber, int number, long group, long student) {
        return db.update("UPDATE students SET group_name=?,admission_year=?,group_number=?,student_number=?,student_group_id=? WHERE id=?", groupName, year, groupNumber, number, group, student);
    }

    @Override
    public int moveStudentLogin(String login, long student) {
        return db.update("UPDATE user_accounts SET username=? WHERE student_id=?", login, student);
    }

    @Override
    public Map<String,Object> course(long id) {
        return db.queryForMap("SELECT * FROM courses WHERE id=?", id);
    }

    @Override
    public Integer courseEnrollmentCount(long id) {
        return db.queryForObject("SELECT count(*) FROM enrollments WHERE course_id=?", Integer.class, id);
    }

    @Override
    public int updateCourse(String title, long teacher, int credits, int capacity, String description, long id) {
        return db.update("UPDATE courses SET title=?,teacher_id=?,credits=?,capacity=?,description=? WHERE id=?", title, teacher, credits, capacity, description, id);
    }

    @Override
    public int deactivateCourse(long id) {
        return db.update("UPDATE courses SET active=FALSE WHERE id=?", id);
    }

    @Override
    public List<Map<String,Object>> studentsByCourse(long id) {
        return db.queryForList("SELECT s.id,s.full_name AS \"fullName\",s.group_name AS \"groupName\",s.email FROM enrollments e JOIN students s ON s.id=e.student_id WHERE e.course_id=? ORDER BY s.full_name", id);
    }

    @Override
    public List<Map<String,Object>> lockGroup(long id) {
        return db.queryForList("SELECT * FROM student_groups WHERE id=? FOR UPDATE", id);
    }

    @Override
    public List<Map<String,Object>> groupByName(String name) {
        return db.queryForList("SELECT * FROM student_groups WHERE group_name=?", name);
    }

    @Override
    public List<Map<String,Object>> lockStudent(long id) {
        return db.queryForList("SELECT * FROM students WHERE id=? FOR UPDATE", id);
    }

    @Override
    public List<Map<String,Object>> teacher(long id) {
        return db.queryForList("SELECT * FROM teachers WHERE id=?", id);
    }

    @Override
    public Integer nextStudentNumber(long group) {
        return db.queryForObject("SELECT COALESCE(max(student_number),0)+1 FROM students WHERE student_group_id=?", Integer.class, group);
    }

    private static String accountColumn(String column) {
        return switch (column) {
            case "student_id", "teacher_id" -> column;
            default -> throw new IllegalArgumentException("Invalid account relation");
        };
    }
    @Override public List<Map<String,Object>> lockAccount(String column, long id) {
        return db.queryForList("SELECT enabled FROM user_accounts WHERE "+accountColumn(column)+"=? FOR UPDATE",id);
    }
    @Override public int setEnabled(String column, boolean enabled, long id) {
        return db.update("UPDATE user_accounts SET enabled=? WHERE "+accountColumn(column)+"=?",enabled,id);
    }
}
