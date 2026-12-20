package ru.campus.portal.service;

import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Provisions only an empty, dedicated Render demonstration database. */
@Component
@Profile("render-demo & prod & !demo")
public class RenderDemoSeeder implements ApplicationRunner, HealthIndicator {
    private final JdbcTemplate db;
    private final PasswordEncoder encoder;
    private final String adminPassword;
    private final String studentPassword;
    private final String teacherPassword;
    private volatile boolean ready;

    public RenderDemoSeeder(JdbcTemplate db, PasswordEncoder encoder,
            @Value("${RENDER_DEMO_ADMIN_PASSWORD:}") String adminPassword,
            @Value("${RENDER_DEMO_STUDENT_PASSWORD:}") String studentPassword,
            @Value("${RENDER_DEMO_TEACHER_PASSWORD:}") String teacherPassword) {
        this.db = db;
        this.encoder = encoder;
        this.adminPassword = adminPassword;
        this.studentPassword = studentPassword;
        this.teacherPassword = teacherPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!"campus_portal_cloud_demo".equals(db.queryForObject("SELECT current_database()", String.class))) {
            throw new IllegalStateException("Render demo requires its dedicated database");
        }
        db.execute("SELECT pg_advisory_xact_lock(734129681)");
        int accounts = count("SELECT count(*) FROM user_accounts");
        if (accounts > 0) {
            int expected = count("""
                SELECT count(*) FROM user_accounts
                WHERE (username='demo.admin' AND role='ADMIN')
                   OR (username='demo.student' AND role='STUDENT')
                   OR (username='demo.teacher' AND role='TEACHER')
                """);
            if (expected != 3 || count("SELECT count(*) FROM student_groups WHERE group_name='Render Demo 01'") != 1) {
                throw new IllegalStateException("Unexpected data in Render demo database");
            }
            markReadyAfterCommit();
            return; // Never reset credentials or overwrite records on restart.
        }
        if (count("SELECT count(*) FROM students") != 0 || count("SELECT count(*) FROM teachers") != 0
                || count("SELECT count(*) FROM courses") != 0 || count("SELECT count(*) FROM student_groups") != 0
                || count("SELECT count(*) FROM academic_years") != 0
                || count("SELECT count(*) FROM faculties") != 0) {
            throw new IllegalStateException("Render demo requires an empty schema");
        }
        validatePasswords();
        long faculty = insert("INSERT INTO faculties(name) VALUES (?) RETURNING id", "Demo Faculty of Technology");
        long department = insert("INSERT INTO departments(faculty_id,name) VALUES (?,?) RETURNING id", faculty, "Demo Computing");
        long program = insert("INSERT INTO academic_programs(department_id,name) VALUES (?,?) RETURNING id", department, "Demo Computer Science");
        long group = insert("""
            INSERT INTO student_groups(group_name,program_name,admission_year,group_number,program_id)
            VALUES ('Render Demo 01','Demo Computer Science',?,1,?) RETURNING id
            """, LocalDate.now(ZoneId.of("Asia/Bishkek")).getYear(), program);
        int admission = db.queryForObject("SELECT admission_year FROM student_groups WHERE id=?", Integer.class, group);
        long student = insert("""
            INSERT INTO students(full_name,group_name,email,admission_year,group_number,student_number,
                                 student_group_id,contract_total,contract_paid)
            VALUES ('Demo Student 001','Render Demo 01','student001@example.invalid',?,1,1,?,100000,25000)
            RETURNING id
            """, admission, group);
        long teacher = insert("INSERT INTO teachers(full_name,email) VALUES (?,?) RETURNING id",
                "Demo Teacher 001", "teacher001@example.invalid");
        long adminAccount = insert("INSERT INTO user_accounts(username,password_hash,role) VALUES ('demo.admin',?,'ADMIN') RETURNING id",
                encoder.encode(adminPassword));
        insert("INSERT INTO user_accounts(username,password_hash,role,student_id) VALUES ('demo.student',?,'STUDENT',?) RETURNING id",
                encoder.encode(studentPassword), student);
        long teacherAccount = insert("INSERT INTO user_accounts(username,password_hash,role,teacher_id) VALUES ('demo.teacher',?,'TEACHER',?) RETURNING id",
                encoder.encode(teacherPassword), teacher);
        long course = insert("INSERT INTO courses(title,teacher_id,credits,capacity,description) VALUES (?,?,3,30,?) RETURNING id",
                "Demo Introduction to Computing", teacher, "Synthetic demonstration course");
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Bishkek"));
        int startYear = today.getMonthValue() >= 9 ? today.getYear() : today.getYear() - 1;
        LocalDate start = LocalDate.of(startYear, 9, 1);
        LocalDate end = LocalDate.of(startYear + 1, 8, 31);
        long year = insert("INSERT INTO academic_years(name,starts_on,ends_on) VALUES (?,?,?) RETURNING id",
                startYear + "/" + (startYear + 1), start, end);
        boolean autumn = today.getMonthValue() >= 9 || today.getMonthValue() == 1;
        long semester = insert("""
            INSERT INTO semesters(academic_year_id,year_starts_on,year_ends_on,name,starts_on,ends_on)
            VALUES (?,?,?,?,?,?) RETURNING id
            """, year, start, end, autumn ? "Autumn" : "Spring",
                autumn ? start : LocalDate.of(startYear + 1, 2, 1),
                autumn ? LocalDate.of(startYear + 1, 1, 31) : end);
        long offering = insert("""
            INSERT INTO course_offerings(course_id,semester_id,teacher_id,student_group_id,section_number,credits,capacity)
            VALUES (?,?,?,?,1,3,30) RETURNING id
            """, course, semester, teacher, group);
        long enrollment = insert("INSERT INTO offering_enrollments(offering_id,student_id) VALUES (?,?) RETURNING id", offering, student);
        db.update("INSERT INTO offering_grades(enrollment_id,assessment,score) VALUES (?,'Demo quiz',85)", enrollment);
        long slot = insert("""
            INSERT INTO schedule(course_id,day_of_week,starts_at,ends_at,room,group_name,offering_id)
            VALUES (?,1,'09:00','10:30','Demo 101','Render Demo 01',?) RETURNING id
            """, course, offering);
        db.update("""
            INSERT INTO attendance(schedule_id,class_date,student_id,status,marked_by)
            VALUES (?,?,?,'PRESENT',?)
            """, slot, today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)), student, teacherAccount);
        db.update("""
            INSERT INTO contract_payments(student_id,receipt,amount,paid_on,recorded_by)
            VALUES (?,'DEMO-001',25000,?,?)
            """, student, today, adminAccount);
        db.update("""
            INSERT INTO audit_log(actor_account_id,action,object_type) VALUES (?,'RENDER_DEMO_SEEDED','DEMO')
            """, adminAccount);
        markReadyAfterCommit();
    }

    @Override
    public Health health() {
        return (ready ? Health.up() : Health.down()).build();
    }

    private void markReadyAfterCommit() {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { ready = true; }
        });
    }

    private int count(String sql) {
        return db.queryForObject(sql, Integer.class);
    }

    private long insert(String sql, Object... args) {
        return db.queryForObject(sql, Long.class, args);
    }

    private void validatePasswords() {
        for (String password : new String[] {adminPassword, studentPassword, teacherPassword}) {
            if (password.isBlank() || password.codePointCount(0, password.length()) < 16
                    || password.getBytes(StandardCharsets.UTF_8).length > 72) {
                throw new IllegalStateException("Render demo passwords must be 16 or more characters and at most 72 UTF-8 bytes");
            }
        }
        if (adminPassword.equals(studentPassword) || adminPassword.equals(teacherPassword)
                || studentPassword.equals(teacherPassword)) {
            throw new IllegalStateException("Render demo passwords must be distinct");
        }
    }
}
