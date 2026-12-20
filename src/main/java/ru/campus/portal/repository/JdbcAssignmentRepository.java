package ru.campus.portal.repository;

import java.util.*;
import java.time.*;
import java.math.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAssignmentRepository implements AssignmentRepository {
    private final JdbcTemplate db;
    public JdbcAssignmentRepository(JdbcTemplate db) { this.db = db; }

    @Override public List<Map<String,Object>> upcomingDeadlines(OffsetDateTime start, OffsetDateTime end) {
        return db.queryForList("SELECT id,course_id,title,due_at FROM assignments WHERE published AND due_at>? AND due_at<=?",start,end);
    }

    @Override public List<Map<String,Object>> unsubmittedRecipients(long assignment) {
        return db.queryForList("SELECT r.student_id FROM assignment_recipients r WHERE r.assignment_id=? AND NOT EXISTS (SELECT 1 FROM assignment_submissions s WHERE s.assignment_id=r.assignment_id AND s.student_id=r.student_id)",assignment);
    }

    @Override
    public List<Long> lockTeacherOffering(long offering, long teacher) {
        return db.queryForList("SELECT course_id FROM course_offerings WHERE id=? AND teacher_id=? FOR SHARE", Long.class, offering, teacher);
    }

    @Override
    public Long create(Long course, long teacher, String title, String description, OffsetDateTime due, String key, String filename, String mime, Long size, Long offering, boolean published, BigDecimal max, boolean resubmission) {
        return db.queryForObject("""
            INSERT INTO assignments(course_id,teacher_id,title,description,due_at,material_storage_key,material_original_name,
            material_mime_type,material_size,offering_id,published,max_score,allow_resubmission)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?) RETURNING id
            """, Long.class, course, teacher, title, description, due, key, filename, mime, size, offering, published, max, resubmission);
    }

    @Override
    public List<String> publish(long id) {
        return db.queryForList("""
            UPDATE assignments SET published=true,updated_at=CURRENT_TIMESTAMP
            WHERE id=? AND NOT published AND due_at>CURRENT_TIMESTAMP RETURNING title
            """, String.class, id);
    }

    @Override
    public List<Long> recipients(long id) {
        return db.queryForList("SELECT student_id FROM assignment_recipients WHERE assignment_id=?", Long.class, id);
    }

    @Override
    public List<Map<String,Object>> lockSubmissionAssignment(long assignment, long student) {
        return db.queryForList("""
            SELECT a.*,a.due_at<clock_timestamp() AS overdue FROM assignments a
            JOIN assignment_recipients r ON r.assignment_id=a.id WHERE a.id=? AND r.student_id=? FOR UPDATE OF a
            """, assignment, student);
    }

    @Override
    public List<Map<String,Object>> lockSubmission(long assignment, long student) {
        return db.queryForList("SELECT id,status,storage_key FROM assignment_submissions WHERE assignment_id=? AND student_id=? FOR UPDATE", assignment, student);
    }

    @Override
    public Long saveSubmission(long assignment, long student, String status, String key, String filename, String mime, long size, String comment) {
        return db.queryForObject("INSERT INTO assignment_submissions(assignment_id,student_id,status,storage_key,original_filename,mime_type,file_size,student_comment) VALUES (?,?,?,?,?,?,?,?) ON CONFLICT(assignment_id,student_id) DO UPDATE SET status=EXCLUDED.status,storage_key=EXCLUDED.storage_key,original_filename=EXCLUDED.original_filename,mime_type=EXCLUDED.mime_type,file_size=EXCLUDED.file_size,student_comment=EXCLUDED.student_comment,teacher_comment='',score=NULL,submitted_at=CURRENT_TIMESTAMP,graded_at=NULL RETURNING id", Long.class, assignment, student, status, key, filename, mime, size, comment);
    }

    @Override
    public List<Map<String,Object>> lockSubmissionForGrade(long id) {
        return db.queryForList("SELECT sub.*,a.teacher_id,a.title,a.offering_id,a.max_score FROM assignment_submissions sub JOIN assignments a ON a.id=sub.assignment_id WHERE sub.id=? FOR UPDATE OF sub", id);
    }

    @Override
    public List<Long> saveOfferingGrade(String assessment, double score, BigDecimal max, long assignment, Object offering, Object student) {
        return db.queryForList("""
                INSERT INTO offering_grades(enrollment_id,assessment,score,max_score,category,weight,assignment_id)
                SELECT id,?,?,?,'ASSIGNMENT',1,? FROM offering_enrollments WHERE offering_id=? AND student_id=?
                ON CONFLICT(enrollment_id,assignment_id) DO UPDATE SET score=excluded.score,
                    max_score=excluded.max_score,graded_at=CURRENT_TIMESTAMP RETURNING id
                """, Long.class, assessment, score, max, assignment, offering, student);
    }

    @Override
    public int gradeSubmission(double score, String comment, long id) {
        return db.update("UPDATE assignment_submissions SET status='GRADED',score=?,teacher_comment=?,graded_at=CURRENT_TIMESTAMP WHERE id=?", score, comment, id);
    }

    @Override
    public List<Map<String,Object>> submissions(long assignment) {
        return db.queryForList("SELECT sub.id,sub.student_id AS \"studentId\",s.full_name AS student,s.group_name AS \"groupName\",sub.status,sub.original_filename AS \"fileName\",sub.file_size AS \"fileSize\",sub.student_comment AS \"studentComment\",sub.teacher_comment AS \"teacherComment\",sub.score,sub.submitted_at AS \"submittedAt\" FROM assignment_submissions sub JOIN students s ON s.id=sub.student_id WHERE sub.assignment_id=? ORDER BY sub.submitted_at", assignment);
    }

    @Override
    public List<Map<String,Object>> submission(long id) {
        return db.queryForList("SELECT * FROM assignment_submissions WHERE id=?", id);
    }

    @Override
    public List<Map<String,Object>> assignment(long id) {
        return db.queryForList("SELECT a.*,c.title AS course FROM assignments a JOIN courses c ON c.id=a.course_id WHERE a.id=?", id);
    }

    @Override
    public Boolean isRecipient(long student, long assignment) {
        return db.queryForObject("SELECT EXISTS(SELECT 1 FROM assignment_recipients WHERE student_id=? AND assignment_id=?)", Boolean.class, student, assignment);
    }

    @Override
    public Integer teacherCourseCount(long course, long teacher) {
        return db.queryForObject("SELECT count(*) FROM courses WHERE id=? AND teacher_id=? AND active", Integer.class, course, teacher);
    }

    @Override
    public Integer teacherAssignmentCount(long assignment, long teacher) {
        return db.queryForObject("SELECT count(*) FROM assignments a JOIN courses c ON c.id=a.course_id LEFT JOIN course_offerings o ON o.id=a.offering_id WHERE a.id=? AND a.teacher_id=? AND COALESCE(o.teacher_id,c.teacher_id)=a.teacher_id", Integer.class, assignment, teacher);
    }

    @Override
    public int notifyTeacher(String message, long related, long actor, long teacher) {
        return db.update("INSERT INTO notifications(user_account_id,type,title,message,link,related_type,related_id,created_by) SELECT id,'ASSIGNMENT_SUBMITTED','Работа отправлена',?, '/assignments','ASSIGNMENT_SUBMISSION',?,? FROM user_accounts WHERE teacher_id=? AND enabled", message, related, actor, teacher);
    }

    private static final String BASE = """
        SELECT a.id,a.course_id AS "courseId",a.offering_id AS "offeringId",a.max_score AS "maxScore",
            a.allow_resubmission AS "allowResubmission",a.published,c.title AS course,a.teacher_id AS "teacherId",
            t.full_name AS teacher,a.title,a.description,a.due_at AS "dueAt",a.material_original_name AS "materialName",
        """;
    private static final String JOINS = """
        FROM assignments a JOIN courses c ON c.id=a.course_id JOIN teachers t ON t.id=a.teacher_id
        LEFT JOIN course_offerings o ON o.id=a.offering_id
        """;
    private static final String STAFF = BASE+" (SELECT count(*) FROM assignment_submissions sub WHERE sub.assignment_id=a.id) AS \"submissionCount\" "+JOINS;

    @Override public List<Map<String,Object>> studentList(long student) {
        return db.queryForList(BASE+"""
            sub.id AS "submissionId",COALESCE(sub.status,CASE WHEN a.due_at<CURRENT_TIMESTAMP THEN 'LATE' ELSE 'NEW' END) AS status,
            sub.score,sub.teacher_comment AS "teacherComment",sub.submitted_at AS "submittedAt"
            """+JOINS+"""
            JOIN assignment_recipients r ON r.assignment_id=a.id AND r.student_id=?
            LEFT JOIN assignment_submissions sub ON sub.assignment_id=a.id AND sub.student_id=r.student_id
            ORDER BY a.due_at
            """,student);
    }
    @Override public List<Map<String,Object>> teacherList(long teacher) {
        return db.queryForList(STAFF+" WHERE a.teacher_id=? AND COALESCE(o.teacher_id,c.teacher_id)=a.teacher_id ORDER BY a.due_at",teacher);
    }
    @Override public List<Map<String,Object>> adminList() {
        return db.queryForList(STAFF+" ORDER BY a.due_at");
    }
}
