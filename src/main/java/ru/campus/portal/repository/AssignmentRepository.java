package ru.campus.portal.repository;

import java.util.*;
import java.time.*;
import java.math.*;

public interface AssignmentRepository {
    List<Map<String,Object>> upcomingDeadlines(java.time.OffsetDateTime start, java.time.OffsetDateTime end);
    List<Map<String,Object>> unsubmittedRecipients(long assignment);
    List<Long> lockTeacherOffering(long offering, long teacher);
    Long create(Long course, long teacher, String title, String description, OffsetDateTime due, String key, String filename, String mime, Long size, Long offering, boolean published, BigDecimal max, boolean resubmission);
    List<String> publish(long id);
    List<Long> recipients(long id);
    List<Map<String,Object>> lockSubmissionAssignment(long assignment, long student);
    List<Map<String,Object>> lockSubmission(long assignment, long student);
    Long saveSubmission(long assignment, long student, String status, String key, String filename, String mime, long size, String comment);
    List<Map<String,Object>> lockSubmissionForGrade(long id);
    List<Long> saveOfferingGrade(String assessment, double score, BigDecimal max, long assignment, Object offering, Object student);
    int gradeSubmission(double score, String comment, long id);
    List<Map<String,Object>> submissions(long assignment);
    List<Map<String,Object>> submission(long id);
    List<Map<String,Object>> assignment(long id);
    Boolean isRecipient(long student, long assignment);
    Integer teacherCourseCount(long course, long teacher);
    Integer teacherAssignmentCount(long assignment, long teacher);
    int notifyTeacher(String message, long related, long actor, long teacher);
    List<Map<String,Object>> studentList(long student);
    List<Map<String,Object>> teacherList(long teacher);
    List<Map<String,Object>> adminList();
}
