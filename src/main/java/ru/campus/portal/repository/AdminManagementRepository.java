package ru.campus.portal.repository;

import java.util.*;
import java.time.*;
import java.math.*;

public interface AdminManagementRepository {
    Long createStudent(String name, Object groupName, String email, BigDecimal total, BigDecimal paid, Object year, Object groupNumber, int number, long group);
    int createStudentAccount(String login, String hash, long student);
    int updateStudent(String name, Object groupName, String email, BigDecimal total, BigDecimal paid, Object year, Object groupNumber, int number, long group, long id);
    int updateStudentLogin(String login, long student);
    Long createTeacher(String name, String email);
    Integer usernameCount(String login);
    int createTeacherAccount(String login, String hash, long teacher);
    int updateTeacher(String name, String email, long id);
    Long createGroup(String name, String program, int year, int number, int credits);
    int updateGroup(String name, String program, int year, int number, int credits, long id);
    int updateGroupStudents(String name, int year, int number, long group);
    int renameGroupSchedule(String name, String oldName);
    List<Map<String,Object>> groupMembers(long group);
    int updateMemberLogin(String login, Object student);
    int moveStudent(Object groupName, Object year, Object groupNumber, int number, long group, long student);
    int moveStudentLogin(String login, long student);
    Map<String,Object> course(long id);
    Integer courseEnrollmentCount(long id);
    int updateCourse(String title, long teacher, int credits, int capacity, String description, long id);
    int deactivateCourse(long id);
    List<Map<String,Object>> studentsByCourse(long id);
    List<Map<String,Object>> lockGroup(long id);
    List<Map<String,Object>> groupByName(String name);
    List<Map<String,Object>> lockStudent(long id);
    List<Map<String,Object>> teacher(long id);
    Integer nextStudentNumber(long group);
    List<Map<String,Object>> lockAccount(String column, long id);
    int setEnabled(String column, boolean enabled, long id);
}
