package ru.campus.portal.repository;

import java.util.*;
import java.time.*;
import java.math.*;

public interface AttendanceRepository {
    List<Map<String,Object>> teacherCourses(long teacher);
    List<Map<String,Object>> offeringRoster(long schedule, LocalDate date, Object offering);
    List<Map<String,Object>> legacyRoster(long schedule, LocalDate date, Object course, Object group);
    Long saveLesson(long schedule, LocalDate original, LocalDate actual, Object start, Object end, Object room, Object status);
    List<Map<String,Object>> offeringEnrollment(long student, Object offering);
    List<Map<String,Object>> legacyEnrollment(long student, long course, Object group);
    List<Map<String,Object>> previousMark(long schedule, LocalDate date, long student);
    Long saveMark(long lesson, long schedule, LocalDate date, long student, String status, String note, long actor);
    List<Map<String,Object>> lockOccurrence(long schedule);
    List<Map<String,Object>> lockOverrides(long schedule, LocalDate date);
    Map<String,Object> overall(long student);
    List<Map<String,Object>> byCourse(long student);
    List<Map<String,Object>> bySemester(long student);
    List<Map<String,Object>> history(long student, int limit);
    Map<String,Object> adminSummary();
}
