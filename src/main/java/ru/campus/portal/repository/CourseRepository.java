package ru.campus.portal.repository;

import java.util.List;
import java.util.Map;
import ru.campus.portal.model.Course;

public interface CourseRepository {
    List<Course> courses();
    Long addCourse(String title, long teacher, int credits, int capacity, String description);
    List<Map<String, Object>> teachers();
    Integer teacherCourseCount(long teacherId, long courseId);
    Integer countCourses();
    Integer countTeachers();
}
