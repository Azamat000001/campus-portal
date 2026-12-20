package ru.campus.portal.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import ru.campus.portal.repository.CourseRepository;
import ru.campus.portal.repository.LegacyEnrollmentRepository;
import ru.campus.portal.repository.LegacyGradeRepository;
import ru.campus.portal.repository.StudentRepository;

class PortalServiceTest {
    private final StudentRepository students = mock(StudentRepository.class);
    private final CourseRepository courses = mock(CourseRepository.class);
    private final LegacyEnrollmentRepository enrollments = mock(LegacyEnrollmentRepository.class);
    private final LegacyGradeRepository grades = mock(LegacyGradeRepository.class);
    private final PortalService service = new PortalService(students, courses, enrollments, grades);

    @Test void enrollmentChecksBeforeInserting() {
        when(enrollments.enrollmentCount(1, 2)).thenReturn(0);
        when(enrollments.hasRoom(2)).thenReturn(1);
        service.enroll(1, 2);
        var order = inOrder(enrollments);
        order.verify(enrollments).enrollmentCount(1, 2);
        order.verify(enrollments).hasRoom(2);
        order.verify(enrollments).insert(1, 2);
    }

    @Test void duplicateAndFullCoursesAreRejected() {
        when(enrollments.enrollmentCount(1, 2)).thenReturn(1, 0);
        when(enrollments.hasRoom(2)).thenReturn(0);
        assertThrows(IllegalArgumentException.class, () -> service.enroll(1, 2));
        verify(enrollments, never()).hasRoom(2);
        assertThrows(IllegalArgumentException.class, () -> service.enroll(1, 2));
        verify(enrollments, never()).insert(anyLong(), anyLong());
    }

    @Test void accessChecksAndGradeWritesUseTheOriginalScopes() {
        when(enrollments.enrollmentCount(1, 2)).thenReturn(1);
        when(courses.teacherCourseCount(3, 2)).thenReturn(0);
        assertTrue(service.studentEnrolled(1, 2));
        assertFalse(service.teacherOwnsCourse(3, 2));
        service.grade(1, 2, 87.5, "Exam");
        verify(grades).grade(1, 2, 87.5, "Exam");
    }

    @Test void dashboardCombinesExistingCounts() {
        when(students.countStudents()).thenReturn(3);
        when(courses.countCourses()).thenReturn(2);
        when(courses.countTeachers()).thenReturn(1);
        when(enrollments.countEnrollments()).thenReturn(4);
        when(students.totalDebt()).thenReturn(new BigDecimal("50"));
        var result = service.dashboard();
        assertEquals(4, result.get("enrollments"));
        assertEquals(new BigDecimal("50"), result.get("totalDebt"));
        assertEquals(5, result.size());
    }

    @Test void readMethodsPreserveRepositoryResults() {
        when(grades.allGrades()).thenReturn(List.of());
        when(enrollments.schedule(1)).thenReturn(List.of());
        assertTrue(service.allGrades().isEmpty());
        assertTrue(service.schedule(1).isEmpty());
        verify(grades).allGrades();
        verify(enrollments).schedule(1);
    }
}
