package ru.campus.portal.repository;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.AuditService;
import ru.campus.portal.service.CalendarExportService;
import ru.campus.portal.service.NotificationService;
import ru.campus.portal.service.ScheduleService;
import ru.campus.portal.service.ScheduleService.OverrideRequest;
import ru.campus.portal.service.ScheduleService.PatternRequest;

// All writes target synthetic fixtures in the dedicated loopback database.
class ScheduleRepositoryIT {
    private static JdbcTemplate db;
    private static ScheduleService schedule;
    private static long actorId;
    private long groupA, groupB, teacherA, teacherB, courseA, courseB, student;
    private String nameA, nameB;
    private PortalUserDetails admin;
    private final LocalDate monday = LocalDate.of(2026, 12, 21);
    private final LocalTime nine = LocalTime.of(9, 0);

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalStateException("Required environment variable: " + name);
        return value;
    }

    @BeforeAll static void connect() {
        String url = required("SCHEDULE_TEST_DB_URL");
        if (!url.matches("jdbc:postgresql://127[.]0[.]0[.]1:[0-9]+/campus_portal_schedule_test"))
            throw new IllegalArgumentException("Only the dedicated loopback schedule test database is allowed");
        var source = new DriverManagerDataSource(url, required("SCHEDULE_TEST_DB_USERNAME"), required("SCHEDULE_TEST_DB_PASSWORD"));
        db = new JdbcTemplate(source);
        assertEquals("campus_portal_schedule_test", db.queryForObject("SELECT current_database()", String.class));
        actorId = db.queryForObject("SELECT id FROM user_accounts WHERE role='ADMIN' ORDER BY id LIMIT 1", Long.class);
        var target = new ScheduleService(new JdbcScheduleRepository(db),
                new AuditService(db, new ObjectMapper().findAndRegisterModules()), new NotificationService(db));
        var proxy = new ProxyFactory(target);
        proxy.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(source), new AnnotationTransactionAttributeSource()));
        schedule = (ScheduleService) proxy.getProxy();
    }

    private long insert(String sql, Object... args) { return db.queryForObject(sql, Long.class, args); }

    private long group(String name) {
        int number = db.queryForObject("""
                SELECT n FROM generate_series(1,99) n WHERE NOT EXISTS
                (SELECT FROM student_groups WHERE admission_year=99 AND group_number=n) ORDER BY n LIMIT 1
                """, Integer.class);
        return insert("INSERT INTO student_groups(group_name,admission_year,group_number) VALUES (?,99,?) RETURNING id", name, number);
    }

    @BeforeEach void fixtures() {
        String suffix = UUID.randomUUID().toString();
        nameA = "IT-A-" + suffix;
        nameB = "IT-B-" + suffix;
        admin = new PortalUserDetails(actorId, "test", "unused", "ADMIN", 0, "Test", null, true);
        groupA = group(nameA);
        groupB = group(nameB);
        teacherA = insert("INSERT INTO teachers(full_name,email) VALUES (?,?) RETURNING id", "Test A", "a-" + suffix + "@example.invalid");
        teacherB = insert("INSERT INTO teachers(full_name,email) VALUES (?,?) RETURNING id", "Test B", "b-" + suffix + "@example.invalid");
        courseA = insert("INSERT INTO courses(title,teacher_id) VALUES (?,?) RETURNING id", "IT-A-" + suffix, teacherA);
        courseB = insert("INSERT INTO courses(title,teacher_id) VALUES (?,?) RETURNING id", "IT-B-" + suffix, teacherB);
        student = insert("""
                INSERT INTO students(full_name,group_name,email,admission_year,group_number,student_number,student_group_id)
                SELECT 'Test student',group_name,?,admission_year,group_number,1,id FROM student_groups WHERE id=? RETURNING id
                """, "s-" + suffix + "@example.invalid", groupA);
        db.update("INSERT INTO enrollments(student_id,course_id) VALUES (?,?)", student, courseA);
    }

    @AfterEach void cleanup() {
        if (courseA != 0 || courseB != 0) {
            db.update("""
                    DELETE FROM audit_log WHERE object_type IN ('SCHEDULE','SCHEDULE_OVERRIDE')
                    AND object_id IN (SELECT id FROM schedule WHERE course_id IN (?,?))
                    """, courseA, courseB);
            db.update("DELETE FROM schedule WHERE course_id IN (?,?)", courseA, courseB);
            db.update("DELETE FROM enrollments WHERE student_id=?", student);
        }
        if (student != 0) db.update("DELETE FROM students WHERE id=?", student);
        db.update("DELETE FROM courses WHERE id IN (?,?)", courseA, courseB);
        db.update("DELETE FROM teachers WHERE id IN (?,?)", teacherA, teacherB);
        db.update("DELETE FROM student_groups WHERE id IN (?,?)", groupA, groupB);
        groupA = groupB = teacherA = teacherB = courseA = courseB = student = 0;
    }

    private PatternRequest pattern(long course, String group, LocalTime start, String room) {
        return new PatternRequest(course, group, 1, start, start.plusHours(1), room);
    }

    private void conflict(Runnable action) {
        assertEquals(409, assertThrows(ResponseStatusException.class, action::run).getStatusCode().value());
    }

    @Test void conflictsMovesRolesAndAuditRemainAtomic() {
        long first = schedule.create(pattern(courseA, nameA, nine, "A"), admin);
        conflict(() -> schedule.create(pattern(courseA, nameB, nine, "B"), admin)); // teacher
        conflict(() -> schedule.create(pattern(courseB, nameA, nine, "B"), admin)); // group
        conflict(() -> schedule.create(pattern(courseB, nameB, nine, "a"), admin)); // room
        long second = schedule.create(pattern(courseB, nameB, nine.plusHours(1), "B"), admin);
        assertEquals(2, db.queryForObject("SELECT count(*) FROM schedule WHERE course_id IN (?,?)", Integer.class, courseA, courseB));
        var conflicting = new OverrideRequest(monday, "MOVED", nine, nine.plusHours(1), "B", "", null, teacherA);
        conflict(() -> schedule.override(second, conflicting, admin));
        assertEquals(0, db.queryForObject("SELECT count(*) FROM schedule_overrides WHERE schedule_id=?", Integer.class, second));
        var moved = new OverrideRequest(monday, "MOVED", nine, nine.plusHours(1), "B", "", monday.plusDays(1), teacherA);
        schedule.override(second, moved, admin);
        conflict(() -> schedule.update(second, pattern(courseB, nameB, nine, "B"), admin));
        var teacher = new PortalUserDetails(0, "test", "", "TEACHER", teacherA, "", "", true);
        var learner = new PortalUserDetails(0, "test", "", "STUDENT", student, "", nameA, true);
        var teacherWeek = schedule.week(teacher, monday, null);
        assertTrue(teacherWeek.stream().anyMatch(e -> e.scheduleId() == second && e.date().equals(monday.plusDays(1))));
        assertTrue(schedule.week(learner, monday, null).stream().anyMatch(e -> e.scheduleId() == first));
        assertTrue(schedule.week(learner, monday, null).stream().noneMatch(e -> e.scheduleId() == second));
        String ics = new String(new CalendarExportService(schedule).week(teacher, monday), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(ics.contains("BEGIN:VEVENT"));
        assertEquals(3, db.queryForObject("""
                SELECT count(*) FROM audit_log WHERE object_id IN (?,?)
                AND object_type IN ('SCHEDULE','SCHEDULE_OVERRIDE')
                """, Integer.class, first, second));
        schedule.delete(second, admin);
        assertFalse(db.queryForObject("SELECT active FROM schedule WHERE id=?", Boolean.class, second));
    }

    @Test void concurrentConflictingCreatesSerialize() throws Exception {
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            java.util.function.Function<PatternRequest, java.util.concurrent.Callable<Integer>> task = request -> () -> {
                start.await();
                try { schedule.create(request, admin); return 201; }
                catch (ResponseStatusException ex) { return ex.getStatusCode().value(); }
            };
            var one = pool.submit(task.apply(pattern(courseA, nameA, nine, "A")));
            var two = pool.submit(task.apply(pattern(courseB, nameA, nine, "B")));
            start.countDown();
            assertEquals(List.of(201, 409), java.util.stream.Stream.of(one.get(20, TimeUnit.SECONDS), two.get(20, TimeUnit.SECONDS)).sorted().toList());
            assertEquals(1, db.queryForObject("SELECT count(*) FROM schedule WHERE course_id IN (?,?)", Integer.class, courseA, courseB));
        } finally {
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(20, TimeUnit.SECONDS));
        }
    }
}
