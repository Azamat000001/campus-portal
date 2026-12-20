package ru.campus.portal.repository;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;
import ru.campus.portal.service.PortalService;

// The academic-integration profile requires a dedicated, migrated local database.
class AcademicRepositoryIT {
    private static JdbcTemplate db;
    private static PortalService portal;
    private static TransactionTemplate transactions;

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalStateException("Required environment variable: " + name);
        return value;
    }

    @BeforeAll static void connect() {
        String url = required("ACADEMIC_TEST_DB_URL");
        if (!url.matches("jdbc:postgresql://127[.]0[.]0[.]1:[0-9]+/campus_portal_academic_test"))
            throw new IllegalArgumentException("Only the dedicated loopback academic test database is allowed");
        var source = new DriverManagerDataSource(url, required("ACADEMIC_TEST_DB_USERNAME"), required("ACADEMIC_TEST_DB_PASSWORD"));
        db = new JdbcTemplate(source);
        assertEquals("campus_portal_academic_test", db.queryForObject("SELECT current_database()", String.class));
        var manager = new DataSourceTransactionManager(source);
        transactions = new TransactionTemplate(manager);
        var target = new PortalService(new JdbcStudentRepository(db), new JdbcCourseRepository(db),
                new JdbcLegacyEnrollmentRepository(db), new JdbcLegacyGradeRepository(db));
        var proxy = new ProxyFactory(target);
        proxy.addAdvice(new TransactionInterceptor(manager, new AnnotationTransactionAttributeSource()));
        portal = (PortalService) proxy.getProxy();
    }

    private static String historyDigest() {
        return db.queryForObject("""
                SELECT md5(COALESCE((SELECT string_agg(to_jsonb(g)::text, '' ORDER BY id) FROM grades g),'')
                    || COALESCE((SELECT string_agg(to_jsonb(e)::text, '' ORDER BY id) FROM enrollments e),''))
                """, String.class);
    }

    @Test void readsRespectExistingScopesAndRelationships() {
        assertFalse(portal.students().isEmpty(), "A seeded test database is required");
        long student = db.queryForObject("""
                SELECT e.student_id FROM enrollments e JOIN courses c ON c.id=e.course_id
                WHERE c.teacher_id IS NOT NULL AND c.active ORDER BY e.id LIMIT 1
                """, Long.class);
        long course = db.queryForObject("""
                SELECT e.course_id FROM enrollments e JOIN courses c ON c.id=e.course_id
                WHERE e.student_id=? AND c.teacher_id IS NOT NULL AND c.active ORDER BY e.id LIMIT 1
                """, Long.class, student);
        long teacher = db.queryForObject("SELECT teacher_id FROM courses WHERE id=?", Long.class, course);
        assertEquals(student, portal.student(student).id());
        assertTrue(portal.studentEnrolled(student, course));
        assertTrue(portal.teacherOwnsCourse(teacher, course));
        assertFalse(portal.teacherOwnsCourse(-1, course));
        assertTrue(portal.studentsForCourse(course, -1).isEmpty());
        assertTrue(portal.studentsForCourse(course, teacher).stream()
                .anyMatch(row -> ((Number) row.get("id")).longValue() == student));
        var expectedCourses = db.queryForList("SELECT course_id FROM enrollments WHERE student_id=? ORDER BY course_id", Long.class, student);
        assertEquals(expectedCourses, portal.coursesForStudent(student).stream()
                .map(row -> ((Number) row.get("id")).longValue()).sorted().toList());
        var expectedGrades = db.queryForList("SELECT id FROM grades WHERE student_id=? ORDER BY id", Long.class, student);
        assertEquals(expectedGrades, portal.grades(student).stream().map(g -> g.id()).sorted().toList());
        assertEquals(db.queryForList("SELECT id FROM grades ORDER BY id", Long.class),
                portal.allGrades().stream().map(g -> g.id()).sorted().toList());
        assertEquals(db.queryForList("SELECT g.id FROM grades g JOIN courses c ON c.id=g.course_id WHERE c.teacher_id=? ORDER BY g.id", Long.class, teacher),
                portal.gradesForTeacher(teacher).stream().map(g -> g.id()).sorted().toList());
        assertEquals(db.queryForList("""
                SELECT sc.id FROM schedule sc JOIN enrollments e ON e.course_id=sc.course_id
                JOIN students s ON s.id=e.student_id WHERE e.student_id=?
                AND (sc.group_name IS NULL OR sc.group_name=s.group_name) ORDER BY sc.id
                """, Long.class, student), portal.schedule(student).stream().map(s -> s.id()).sorted().toList());
        assertEquals(db.queryForObject("SELECT count(*) FROM enrollments", Integer.class), portal.dashboard().get("enrollments"));
        assertEquals(db.queryForObject("SELECT count(*) FROM courses WHERE active", Integer.class), portal.courses().size());
    }

    @Test void syntheticWritesAndEnrollmentTransactionLeaveHistoryUntouched() {
        String before = historyDigest();
        transactions.executeWithoutResult(tx -> {
            tx.setRollbackOnly();
            String suffix = UUID.randomUUID().toString();
            long group = db.queryForObject("SELECT id FROM student_groups ORDER BY id LIMIT 1", Long.class);
            long student = db.queryForObject("""
                    INSERT INTO students(full_name,group_name,email,admission_year,group_number,student_number,student_group_id)
                    SELECT 'Synthetic test',group_name,?,admission_year,group_number,
                      (SELECT max(student_number)+1 FROM students WHERE student_group_id=?),id
                    FROM student_groups WHERE id=? RETURNING id
                    """, Long.class, suffix + "@example.invalid", group, group);
            long teacher = db.queryForObject("SELECT id FROM teachers ORDER BY id LIMIT 1", Long.class);
            long course = portal.addCourse("Synthetic " + suffix, teacher, 3, 2, "Test");
            portal.enroll(student, course);
            assertTrue(portal.studentEnrolled(student, course));
            portal.grade(student, course, 75, "Synthetic exam");
            portal.grade(student, course, 85, "Synthetic exam");
            assertEquals(85.0, portal.grades(student).get(0).score());
            assertThrows(IllegalArgumentException.class, () -> portal.enroll(student, course));
            // The failed nested transaction marks the outer transaction rollback-only.
        });
        assertEquals(before, historyDigest());
    }
}
