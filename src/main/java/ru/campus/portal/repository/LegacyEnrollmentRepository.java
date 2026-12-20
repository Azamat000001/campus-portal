package ru.campus.portal.repository;

import java.util.List;
import java.util.Map;
import ru.campus.portal.model.ScheduleItem;

public interface LegacyEnrollmentRepository {
    List<Map<String, Object>> coursesForStudent(long id);
    List<ScheduleItem> schedule(long id);
    List<Map<String, Object>> studentsForCourse(long courseId, long teacherId);
    Integer enrollmentCount(long studentId, long courseId);
    Integer hasRoom(long courseId);
    void insert(long studentId, long courseId);
    Integer countEnrollments();
}
