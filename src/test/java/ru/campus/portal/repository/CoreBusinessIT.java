package ru.campus.portal.repository;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.*;

class CoreBusinessIT {
    private static JdbcTemplate db;
    private static DataSourceTransactionManager manager;
    private static OfferingService offerings;
    private static AttendanceService attendance;

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalStateException("Required environment variable: " + name);
        return value;
    }

    private static <T> T transactional(T target, Class<T> type) {
        var proxy = new ProxyFactory(target);
        proxy.addAdvice(new TransactionInterceptor(manager, new AnnotationTransactionAttributeSource()));
        return type.cast(proxy.getProxy());
    }

    @BeforeAll static void connect() {
        String url = required("CORE_TEST_DB_URL");
        if (!url.matches("jdbc:postgresql://127[.]0[.]0[.]1:[0-9]+/campus_portal_core_test"))
            throw new IllegalArgumentException("Only the dedicated loopback core test database is allowed");
        var source = new DriverManagerDataSource(url, required("CORE_TEST_DB_USERNAME"), required("CORE_TEST_DB_PASSWORD"));
        db = new JdbcTemplate(source);
        assertEquals("campus_portal_core_test", db.queryForObject("SELECT current_database()", String.class));
        manager = new DataSourceTransactionManager(source);
        var audit = new AuditService(db, new ObjectMapper().findAndRegisterModules());
        offerings = transactional(new OfferingService(new JdbcOfferingRepository(db), audit), OfferingService.class);
        attendance = transactional(new AttendanceService(new JdbcAttendanceRepository(db), audit,
                new NotificationService(db)), AttendanceService.class);
    }

    private long insert(String sql, Object... args) { return db.queryForObject(sql, Long.class, args); }

    private long student(long group, int number, String suffix) {
        return insert("""
                INSERT INTO students(full_name,group_name,email,admission_year,group_number,student_number,student_group_id)
                SELECT 'Test student',group_name,?,admission_year,group_number,?,id
                FROM student_groups WHERE id=? RETURNING id
                """, number + "-" + suffix + "@example.invalid", number, group);
    }

    private void status(int expected, Runnable action) {
        assertEquals(expected, assertThrows(ResponseStatusException.class, action::run).getStatusCode().value());
    }

    @Test void offeringAndAttendanceKeepAccessAndAtomicity() {
        new TransactionTemplate(manager).executeWithoutResult(tx -> {
            tx.setRollbackOnly();
            var nested = new TransactionTemplate(manager);
            nested.setPropagationBehavior(TransactionDefinition.PROPAGATION_NESTED);
            String suffix = UUID.randomUUID().toString();
            int number = db.queryForObject("""
                    SELECT n FROM generate_series(1,99) n WHERE NOT EXISTS
                    (SELECT FROM student_groups WHERE admission_year=99 AND group_number=n) ORDER BY n LIMIT 1
                    """, Integer.class);
            long group = insert("INSERT INTO student_groups(group_name,admission_year,group_number) VALUES (?,99,?) RETURNING id", "IT-" + suffix, number);
            long teacher = insert("INSERT INTO teachers(full_name,email) VALUES ('Test teacher',?) RETURNING id", suffix + "@example.invalid");
            long teacherAccount = insert("INSERT INTO user_accounts(username,password_hash,role,teacher_id) VALUES (?,'unused','TEACHER',?) RETURNING id", "t-" + suffix, teacher);
            long adminAccount = insert("INSERT INTO user_accounts(username,password_hash,role) VALUES (?,'unused','ADMIN') RETURNING id", "a-" + suffix);
            long student = student(group, 1, suffix), other = student(group, 2, suffix);
            long studentAccount = insert("INSERT INTO user_accounts(username,password_hash,role,student_id) VALUES (?,'unused','STUDENT',?) RETURNING id", "s-" + suffix, student);
            long course = insert("INSERT INTO courses(title,teacher_id) VALUES (?,?) RETURNING id", "IT-" + suffix, teacher);
            long year = insert("INSERT INTO academic_years(name,starts_on,ends_on) VALUES (?,'2025-01-01','2025-12-31') RETURNING id", "IT-" + suffix);
            long semester = insert("""
                    INSERT INTO semesters(academic_year_id,year_starts_on,year_ends_on,name,starts_on,ends_on)
                    SELECT id,starts_on,ends_on,'Test',starts_on,ends_on FROM academic_years WHERE id=? RETURNING id
                    """, year);
            var admin = new PortalUserDetails(adminAccount,"test","unused","ADMIN",0,"Test",null,true);
            var instructor = new PortalUserDetails(teacherAccount,"test","unused","TEACHER",teacher,"Test",null,true);
            var learner = new PortalUserDetails(studentAccount,"test","unused","STUDENT",student,"Test",null,true);

            long offering = offerings.create(new OfferingService.Input(course,semester,teacher,group,1,3,1),admin);
            long enrollment = offerings.enroll(offering,new OfferingService.Enrollment(student),admin);
            status(409, () -> nested.executeWithoutResult(s -> offerings.enroll(offering,new OfferingService.Enrollment(other),admin)));
            status(403, () -> nested.executeWithoutResult(s -> offerings.enroll(offering,new OfferingService.Enrollment(other),learner)));
            long grade = offerings.grade(offering,new OfferingService.Mark(enrollment,"Exam",BigDecimal.valueOf(88)),instructor);
            assertEquals(grade, offerings.grade(offering,new OfferingService.Mark(enrollment,"Exam",BigDecimal.valueOf(88)),instructor));
            assertEquals(1, offerings.roster(offering,learner).size());
            status(403, () -> nested.executeWithoutResult(s -> offerings.grade(offering,new OfferingService.Mark(enrollment,"Exam",BigDecimal.ONE),admin)));

            db.update("INSERT INTO enrollments(student_id,course_id) VALUES (?,?)", student, course);
            long pattern = insert("""
                    INSERT INTO schedule(course_id,day_of_week,starts_at,ends_at,room,group_name)
                    SELECT ?,1,'09:00','10:00','IT',group_name FROM student_groups WHERE id=? RETURNING id
                    """, course, group);
            LocalDate date = LocalDate.of(2025,1,6);
            status(403, () -> nested.executeWithoutResult(savepoint -> attendance.save(teacher,pattern,date,
                    List.of(new AttendanceService.Entry(student,"PRESENT",""),
                            new AttendanceService.Entry(other,"ABSENT","")),instructor)));
            assertEquals(0, db.queryForObject("SELECT count(*) FROM attendance WHERE schedule_id=?", Integer.class, pattern));
            assertEquals(0, db.queryForObject("SELECT count(*) FROM lesson_sessions WHERE schedule_id=?", Integer.class, pattern));
            assertEquals(1, attendance.save(teacher,pattern,date,List.of(new AttendanceService.Entry(student,"PRESENT","")),instructor));
            assertEquals(1, attendance.roster(teacher,pattern,date).size());
            assertEquals(100.0, ((Number) ((java.util.Map<?,?>) attendance.summary(student).get("overall")).get("rate")).doubleValue());
        });
    }
}
