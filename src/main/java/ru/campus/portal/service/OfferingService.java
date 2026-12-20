package ru.campus.portal.service;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class OfferingService {
    private final JdbcTemplate db;
    private final AuditService audit;

    public OfferingService(JdbcTemplate db, AuditService audit) {
        this.db = db;
        this.audit = audit;
    }

    public record Input(@Positive long courseId, @Positive long semesterId, @Positive long teacherId,
                        @Positive long groupId, @Positive int sectionNumber, @Positive int credits,
                        @Positive int capacity) {}
    public record Enrollment(@Positive long studentId) {}
    public record Mark(@Positive long enrollmentId, @NotBlank @Size(max=120) String assessment,
                       @NotNull @DecimalMin("0") @Digits(integer=5,fraction=2) BigDecimal score,
                       @Positive @Digits(integer=5,fraction=2) BigDecimal maxScore,
                       @Pattern(regexp="ASSIGNMENT|MIDTERM|EXAM|FINAL") String category,
                       @Positive @Digits(integer=5,fraction=2) BigDecimal weight) {
        public Mark(long enrollmentId,String assessment,BigDecimal score) {
            this(enrollmentId,assessment,score,null,null,null);
        }
        public Mark {
            if (maxScore==null) maxScore=BigDecimal.valueOf(100);
            if (category==null) category="ASSIGNMENT";
            if (weight==null) weight=BigDecimal.ONE;
        }
        @AssertTrue(message="Проверьте баллы и название работы")
        public boolean isValidMark() {
            return score!=null && score.compareTo(maxScore)<=0 && assessment!=null &&
                   !assessment.strip().startsWith("Задание #");
        }
    }
    public record Offering(long id,String course,String semester,String teacher,String groupName,
                           int capacity,int credits,long enrolled) {}
    public record Grade(String assessment,BigDecimal score) {}
    public record StudentRow(long enrollmentId,long studentId,String fullName,List<Grade> grades) {}

    private static ResponseStatusException forbidden() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, "Нет доступа к проведению курса");
    }

    public List<Offering> list(PortalUserDetails user) {
        if (user == null) throw forbidden();
        return db.query("""
                SELECT o.id,c.title,s.name,t.full_name,g.group_name,o.capacity,o.credits,
                       (SELECT COUNT(*) FROM offering_enrollments e WHERE e.offering_id=o.id)
                FROM course_offerings o JOIN courses c ON c.id=o.course_id
                JOIN semesters s ON s.id=o.semester_id JOIN teachers t ON t.id=o.teacher_id
                JOIN student_groups g ON g.id=o.student_group_id
                WHERE ?='ADMIN' OR (?='TEACHER' AND o.teacher_id=?)
                   OR (?='STUDENT' AND EXISTS (SELECT 1 FROM offering_enrollments e
                        WHERE e.offering_id=o.id AND e.student_id=?))
                ORDER BY s.starts_on DESC,c.title,o.id
                """, (rs,i) -> new Offering(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),
                rs.getString(5),rs.getInt(6),rs.getInt(7),rs.getLong(8)),
                user.role(),user.role(),user.personId(),user.role(),user.personId());
    }

    @Transactional
    public long create(Input input, PortalUserDetails user) {
        if (user == null || !"ADMIN".equals(user.role())) throw forbidden();
        var ids = db.queryForList("""
                INSERT INTO course_offerings(course_id,semester_id,teacher_id,student_group_id,section_number,credits,capacity)
                SELECT c.id,?, ?,g.id,?,?,? FROM courses c CROSS JOIN student_groups g
                WHERE c.id=? AND g.id=? AND c.active AND g.active RETURNING id
                """, Long.class,input.semesterId(),input.teacherId(),input.sectionNumber(),input.credits(),
                input.capacity(),input.courseId(),input.groupId());
        if (ids.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Выберите активный курс и группу");
        audit.record(user,"OFFERING_CREATED","COURSE_OFFERING",ids.get(0),null,input);
        return ids.get(0);
    }

    @Transactional
    public long enroll(long id, Enrollment input, PortalUserDetails user) {
        if (user == null || !"ADMIN".equals(user.role())) throw forbidden();
        // Separate count statement after the lock sees the previous transaction's committed insert.
        var capacities = db.queryForList("SELECT capacity FROM course_offerings WHERE id=? FOR UPDATE",Integer.class,id);
        if (capacities.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Проведение курса не найдено");
        long count = db.queryForObject("SELECT COUNT(*) FROM offering_enrollments WHERE offering_id=?",Long.class,id);
        if (count >= capacities.get(0)) throw new ResponseStatusException(HttpStatus.CONFLICT,"Свободных мест нет");
        var ids = db.queryForList("""
                INSERT INTO offering_enrollments(offering_id,student_id)
                SELECT o.id,s.id FROM course_offerings o JOIN students s ON s.student_group_id=o.student_group_id
                WHERE o.id=? AND s.id=? FOR SHARE OF s RETURNING id
                """, Long.class,id,input.studentId());
        if (ids.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Студент не входит в группу");
        audit.record(user,"OFFERING_ENROLLED","OFFERING_ENROLLMENT",ids.get(0),null,
                Map.of("studentId",input.studentId(),"offeringId",id));
        return ids.get(0);
    }

    @Transactional(readOnly=true)
    public List<StudentRow> roster(long id, PortalUserDetails user) {
        if (user == null) throw forbidden();
        var rows = new LinkedHashMap<Long,StudentRow>();
        boolean[] allowed = {false};
        db.query("""
                SELECT e.id,s.id,s.full_name,g.assessment,g.score
                FROM course_offerings o
                LEFT JOIN offering_enrollments e ON e.offering_id=o.id
                LEFT JOIN students s ON s.id=e.student_id
                LEFT JOIN offering_grades g ON g.enrollment_id=e.id
                WHERE o.id=? AND (?='ADMIN' OR (?='TEACHER' AND o.teacher_id=?) OR (?='STUDENT' AND e.student_id=?))
                ORDER BY s.full_name,e.id,g.assessment
                """, (RowCallbackHandler) rs -> {
                    allowed[0] = true;
                    long enrollmentId = rs.getLong(1);
                    if (rs.wasNull()) return;
                    if (!rows.containsKey(enrollmentId)) {
                        rows.put(enrollmentId,new StudentRow(enrollmentId,rs.getLong(2),rs.getString(3),new ArrayList<>()));
                    }
                    if (rs.getString(4) != null) rows.get(enrollmentId).grades().add(new Grade(rs.getString(4),rs.getBigDecimal(5)));
                },id,user.role(),user.role(),user.personId(),user.role(),user.personId());
        if (!allowed[0]) throw forbidden();
        return List.copyOf(rows.values());
    }

    @Transactional
    public long grade(long id, Mark input, PortalUserDetails user) {
        if (user == null || !"TEACHER".equals(user.role())) throw forbidden();
        if (!input.isValidMark()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        boolean defaults = input.maxScore().compareTo(BigDecimal.valueOf(100))==0 &&
                input.weight().compareTo(BigDecimal.ONE)==0 && input.category().equals("ASSIGNMENT");
        String sql = """
                INSERT INTO offering_grades(enrollment_id,assessment,score,max_score,category,weight,graded_at)
                SELECT e.id,?,?,%s,CURRENT_TIMESTAMP FROM offering_enrollments e
                JOIN course_offerings o ON o.id=e.offering_id
                WHERE o.id=? AND o.teacher_id=? AND e.id=?
                ON CONFLICT(enrollment_id,assessment)
                DO UPDATE SET score=EXCLUDED.score,max_score=EXCLUDED.max_score,category=EXCLUDED.category,
                    weight=EXCLUDED.weight,graded_at=CURRENT_TIMESTAMP
                WHERE offering_grades.assignment_id IS NULL AND
                    (offering_grades.score,offering_grades.max_score,offering_grades.category,offering_grades.weight)
                    IS DISTINCT FROM (EXCLUDED.score,EXCLUDED.max_score,EXCLUDED.category,EXCLUDED.weight)
                RETURNING id
                """.formatted(defaults ? "100,'ASSIGNMENT',1" : "?,?,?");
        Object[] args = defaults ?
                new Object[]{input.assessment().strip(),input.score(),id,user.personId(),input.enrollmentId()} :
                new Object[]{input.assessment().strip(),input.score(),input.maxScore(),input.category(),input.weight(),
                        id,user.personId(),input.enrollmentId()};
        var ids = db.queryForList(sql,Long.class,args);
        if (ids.isEmpty()) {
            var unchanged = db.queryForList("""
                    SELECT g.id FROM offering_grades g JOIN offering_enrollments e ON e.id=g.enrollment_id
                    JOIN course_offerings o ON o.id=e.offering_id
                    WHERE o.id=? AND o.teacher_id=? AND e.id=? AND g.assessment=? AND g.score=?
                    AND g.max_score=? AND g.category=? AND g.weight=? AND g.assignment_id IS NULL
                    """,Long.class,id,user.personId(),input.enrollmentId(),input.assessment().strip(),input.score(),
                    input.maxScore(),input.category(),input.weight());
            if (unchanged.isEmpty()) throw forbidden();
            return unchanged.get(0);
        }
        db.update("""
                INSERT INTO notifications(user_account_id,type,title,message,link,related_type,related_id,created_by)
                SELECT u.id,'OFFERING_GRADE','Оценка за семестр',c.title || ' · ' || g.assessment || ' · ' || g.score,
                       '/offerings','OFFERING_GRADE',g.id,?
                FROM offering_grades g JOIN offering_enrollments e ON e.id=g.enrollment_id
                JOIN course_offerings o ON o.id=e.offering_id JOIN courses c ON c.id=o.course_id
                JOIN user_accounts u ON u.student_id=e.student_id AND u.enabled WHERE g.id=?
                """,user.id(),ids.get(0));
        audit.record(user,"OFFERING_GRADED","OFFERING_GRADE",ids.get(0),null,input);
        return ids.get(0);
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> history(long id, PortalUserDetails user) {
        roster(id,user);
        return db.queryForList("""
            SELECT e.id AS "enrollmentId",g.assessment,g.max_score AS "maxScore",g.category,g.weight,
                   g.assignment_id AS "assignmentId",a.created_at AS "changedAt",
                   a.new_value->>'score' AS "previousScore",a.new_value->>'maxScore' AS "previousMax"
              FROM offering_grades g JOIN offering_enrollments e ON g.enrollment_id=e.id
              JOIN course_offerings o ON o.id=e.offering_id
              LEFT JOIN audit_log a ON a.object_type='OFFERING_GRADE' AND a.object_id=g.id
             WHERE o.id=? AND (?='ADMIN' OR (?='TEACHER' AND o.teacher_id=?) OR (?='STUDENT' AND e.student_id=?))
             ORDER BY a.id DESC
            """,id,user.role(),user.role(),user.personId(),user.role(),user.personId());
    }
}
