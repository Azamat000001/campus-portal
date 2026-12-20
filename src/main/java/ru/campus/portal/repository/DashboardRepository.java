package ru.campus.portal.repository;

import java.util.*;
import java.time.*;
import java.math.*;

public interface DashboardRepository {
    Map<String,Object> studentAcademic(long student);
    Map<String,Object> studentFinance(long student);
    List<Map<String,Object>> recentGrades(long student);
    List<Map<String,Object>> teacherCourses(long teacher);
    Long teacherStudentCount(long teacher);
    Long teacherPendingCount(long teacher);
}
