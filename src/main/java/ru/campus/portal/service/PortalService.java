package ru.campus.portal.service;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.campus.portal.model.Course;
import ru.campus.portal.model.Grade;
import ru.campus.portal.model.ScheduleItem;
import ru.campus.portal.model.Student;
import ru.campus.portal.repository.CourseRepository;
import ru.campus.portal.repository.LegacyEnrollmentRepository;
import ru.campus.portal.repository.LegacyGradeRepository;
import ru.campus.portal.repository.StudentRepository;

@Service
public class PortalService {
    private final StudentRepository students;
    private final CourseRepository courses;
    private final LegacyEnrollmentRepository enrollments;
    private final LegacyGradeRepository grades;

    public PortalService(StudentRepository students, CourseRepository courses,
                         LegacyEnrollmentRepository enrollments, LegacyGradeRepository grades) {
        this.students = students;
        this.courses = courses;
        this.enrollments = enrollments;
        this.grades = grades;
    }

    public List<Student> students() { return students.students(); }
    public Student student(long id) { return students.student(id); }
    public List<Course> courses() { return courses.courses(); }
    public List<Map<String, Object>> coursesForStudent(long id) { return enrollments.coursesForStudent(id); }
    public List<ScheduleItem> schedule(long id) { return enrollments.schedule(id); }
    public List<Grade> grades(long id) { return grades.grades(id); }
    public List<Grade> allGrades() { return grades.allGrades(); }
    public List<Grade> gradesForTeacher(long teacherId) { return grades.gradesForTeacher(teacherId); }
    public List<Map<String, Object>> teachers() { return courses.teachers(); }
    public List<Map<String, Object>> studentsForCourse(long courseId, long teacherId) {
        return enrollments.studentsForCourse(courseId, teacherId);
    }
    public boolean studentEnrolled(long studentId, long courseId) {
        Integer count = enrollments.enrollmentCount(studentId, courseId);
        return count != null && count > 0;
    }
    public boolean teacherOwnsCourse(long teacherId, long courseId) {
        Integer count = courses.teacherCourseCount(teacherId, courseId);
        return count != null && count > 0;
    }

    @Transactional
    public void enroll(long studentId, long courseId) {
        if (studentEnrolled(studentId, courseId)) throw new IllegalArgumentException("Вы уже записаны на этот курс");
        Integer room = enrollments.hasRoom(courseId);
        if (room == null) throw new IllegalArgumentException("Курс не найден");
        if (room == 0) throw new IllegalArgumentException("На курсе нет свободных мест");
        enrollments.insert(studentId, courseId);
    }

    public void grade(long studentId, long courseId, double score, String assessment) {
        grades.grade(studentId, courseId, score, assessment);
    }

    public Long addCourse(String title, long teacher, int credits, int capacity, String description) {
        return courses.addCourse(title, teacher, credits, capacity, description);
    }

    public Map<String, Object> dashboard() {
        var studentCount = students.countStudents();
        var courseCount = courses.countCourses();
        var teacherCount = courses.countTeachers();
        var enrollmentCount = enrollments.countEnrollments();
        var debt = students.totalDebt();
        return Map.of("students", studentCount, "courses", courseCount, "teachers", teacherCount,
                "enrollments", enrollmentCount, "totalDebt", debt);
    }
}
