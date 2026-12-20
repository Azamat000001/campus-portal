package ru.campus.portal.repository;

import java.sql.Time;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.campus.portal.model.CalendarEvent;

@Repository
public class JdbcScheduleRepository implements ScheduleRepository {
    private final JdbcTemplate db;

    public JdbcScheduleRepository(JdbcTemplate db) {
        this.db = db;
    }

    private static final String OCCURRENCES = """
        instances AS (
            SELECT d.actual,s.id,d.actual AS original FROM days d
            JOIN schedule s ON s.day_of_week=extract(isodow FROM d.actual)
            WHERE NOT EXISTS (SELECT FROM schedule_overrides x WHERE x.schedule_id=s.id AND x.class_date=d.actual)
            UNION ALL
            SELECT d.actual,x.schedule_id,x.class_date FROM days d
            JOIN schedule_overrides x ON COALESCE(x.target_date,x.class_date)=d.actual
        ), events AS (
            SELECT i.actual,i.original,s.id,s.course_id,c.title,s.group_name,s.offering_id,o.semester_id,
                COALESCE(x.substitute_teacher_id,o.teacher_id,c.teacher_id) AS teacher_id,x.substitute_teacher_id,
                COALESCE(x.starts_at,s.starts_at) AS starts_at,COALESCE(x.ends_at,s.ends_at) AS ends_at,
                COALESCE(x.room,s.room) AS room,COALESCE(x.status,'SCHEDULED') AS status,COALESCE(x.reason,'') AS reason
            FROM instances i JOIN schedule s ON s.id=i.id JOIN courses c ON c.id=s.course_id
            LEFT JOIN course_offerings o ON o.id=s.offering_id LEFT JOIN semesters m ON m.id=o.semester_id
            LEFT JOIN schedule_overrides x ON x.schedule_id=s.id AND x.class_date=i.original
            WHERE s.active AND c.active AND (m.id IS NULL OR i.actual BETWEEN m.starts_on AND m.ends_on)
        )
        """;

    @Override
    public List<CalendarEvent> week(LocalDate start, String role, long personId, String group) {
        return db.query("""
            WITH days AS (SELECT CAST(? AS date)+i AS actual FROM generate_series(0,6) i),
            """ + OCCURRENCES + """
            SELECT e.*,t.full_name AS teacher FROM events e LEFT JOIN teachers t ON t.id=e.teacher_id
            WHERE (?='ADMIN' AND (CAST(? AS text) IS NULL OR e.group_name=?))
                OR (?='TEACHER' AND e.teacher_id=?)
                OR (?='STUDENT' AND (
                    EXISTS (SELECT FROM offering_enrollments oe WHERE oe.offering_id=e.offering_id AND oe.student_id=?)
                    OR (e.offering_id IS NULL AND EXISTS (
                        SELECT FROM enrollments en JOIN students st ON st.id=en.student_id
                        WHERE en.course_id=e.course_id AND st.id=? AND (e.group_name IS NULL OR st.group_name=e.group_name)))
                ))
            ORDER BY e.actual,e.starts_at,e.id
            """, (rs,i) -> new CalendarEvent(rs.getLong("id"),rs.getLong("course_id"),rs.getString("title"),
                rs.getString("teacher"),rs.getString("group_name"),rs.getDate("actual").toLocalDate().getDayOfWeek().getValue(),
                rs.getDate("actual").toLocalDate(),rs.getTime("starts_at").toLocalTime(),rs.getTime("ends_at").toLocalTime(),
                rs.getString("room"),rs.getString("status"),rs.getString("reason"),(Long)rs.getObject("offering_id"),
                (Long)rs.getObject("semester_id"),rs.getDate("original").toLocalDate(),(Long)rs.getObject("substitute_teacher_id")),
                start,role,group,group,role,personId,role,personId,personId);
    }

    @Override public void lockWrites() {
        db.execute("LOCK TABLE schedule, schedule_overrides IN SHARE ROW EXCLUSIVE MODE");
    }

    @Override public List<Map<String, Object>> patternForUpdate(long id) {
        return db.queryForList("""
            SELECT s.*,c.title AS course,m.starts_on,m.ends_on FROM schedule s JOIN courses c ON c.id=s.course_id
            LEFT JOIN course_offerings o ON o.id=s.offering_id LEFT JOIN semesters m ON m.id=o.semester_id
            WHERE s.id=? AND s.active FOR UPDATE OF s
            """,id);
    }

    @Override public List<Map<String, Object>> resolveOffering(long offeringId, int weekday) {
        return db.queryForList("""
            SELECT o.course_id,g.group_name FROM course_offerings o
            JOIN student_groups g ON g.id=o.student_group_id JOIN semesters m ON m.id=o.semester_id
            WHERE o.id=? AND m.starts_on + ((? - extract(isodow FROM m.starts_on)::int + 7)%7) <= m.ends_on
            """,offeringId,weekday);
    }

    @Override public boolean groupExists(String group) {
        Integer n=db.queryForObject("SELECT count(*) FROM student_groups WHERE group_name=? AND active",Integer.class,group);
        return n!=null && n>0;
    }

    @Override public boolean courseExists(long id) {
        Integer n=db.queryForObject("SELECT count(*) FROM courses WHERE id=? AND active",Integer.class,id);
        return n!=null && n>0;
    }

    @Override public boolean hasHistory(long id) {
        return Boolean.TRUE.equals(db.queryForObject("""
            SELECT EXISTS(SELECT FROM lesson_sessions WHERE schedule_id=? UNION ALL
                          SELECT FROM attendance WHERE schedule_id=? UNION ALL
                          SELECT FROM schedule_overrides WHERE schedule_id=?)
            """,Boolean.class,id,id,id));
    }

    @Override public boolean hasAttendance(long id, LocalDate date) {
        return Boolean.TRUE.equals(db.queryForObject(
                "SELECT EXISTS(SELECT FROM attendance WHERE schedule_id=? AND class_date=?)",Boolean.class,id,date));
    }

    @Override public Long insertPattern(long course, int day, LocalTime start, LocalTime end,
                                         String room, String group, Long offering) {
        return db.queryForObject("""
            INSERT INTO schedule(course_id,day_of_week,starts_at,ends_at,room,group_name,offering_id)
            VALUES (?,?,?,?,?,?,?) RETURNING id
            """,Long.class,course,day,Time.valueOf(start),Time.valueOf(end),room,group,offering);
    }

    @Override public void updatePattern(long id, long course, int day, LocalTime start, LocalTime end,
                                         String room, String group) {
        db.update("UPDATE schedule SET course_id=?,day_of_week=?,starts_at=?,ends_at=?,room=?,group_name=? WHERE id=?",
                course,day,Time.valueOf(start),Time.valueOf(end),room,group,id);
    }

    @Override public void deactivate(long id) {
        db.update("UPDATE schedule SET active=FALSE WHERE id=?",id);
    }

    @Override public List<Map<String, Object>> overrides(long id, LocalDate date) {
        return db.queryForList("""
            SELECT status,starts_at,ends_at,room,reason,target_date,substitute_teacher_id
            FROM schedule_overrides WHERE schedule_id=? AND class_date=?
            """,id,date);
    }

    @Override public void saveOverride(long id, LocalDate date, String status, LocalTime start, LocalTime end,
                                        String room, String reason, long actor, LocalDate target, Long substitute) {
        db.update("""
            INSERT INTO schedule_overrides(schedule_id,class_date,status,starts_at,ends_at,room,reason,created_by,target_date,substitute_teacher_id)
            VALUES (?,?,?,?,?,?,?,?,?,?) ON CONFLICT(schedule_id,class_date) DO UPDATE SET
            target_date=EXCLUDED.target_date,substitute_teacher_id=EXCLUDED.substitute_teacher_id,
            status=EXCLUDED.status,starts_at=EXCLUDED.starts_at,ends_at=EXCLUDED.ends_at,room=EXCLUDED.room,
            reason=EXCLUDED.reason,created_by=EXCLUDED.created_by,created_at=CURRENT_TIMESTAMP
            """,id,date,status,start==null?null:Time.valueOf(start),end==null?null:Time.valueOf(end),
                room,reason,actor,target,substitute);
    }

    @Override public List<Long> offeringStudents(long offering) {
        return db.queryForList("SELECT student_id FROM offering_enrollments WHERE offering_id=?",Long.class,offering);
    }

    @Override public List<PatternDay> legacyPatternsForCourse(long course) {
        return db.query("SELECT id,day_of_week FROM schedule WHERE active AND offering_id IS NULL AND course_id=?",
                (rs,n) -> new PatternDay(rs.getLong(1),rs.getInt(2)),course);
    }

    @Override public List<SlotRow> slots(int weekday) {
        return db.query("""
            SELECT s.id,COALESCE(o.teacher_id,c.teacher_id),s.group_name,s.room,s.starts_at,s.ends_at,
                   m.starts_on+((s.day_of_week-extract(isodow FROM m.starts_on)::int+7)%7),m.ends_on
            FROM schedule s JOIN courses c ON c.id=s.course_id
            LEFT JOIN course_offerings o ON o.id=s.offering_id LEFT JOIN semesters m ON m.id=o.semester_id
            WHERE s.active AND c.active AND s.day_of_week=?
            """, (rs,n) -> new SlotRow(rs.getLong(1),rs.getLong(2),rs.getString(3),rs.getString(4),
                rs.getObject(5,LocalTime.class),rs.getObject(6,LocalTime.class),
                Objects.requireNonNullElse(rs.getObject(7,LocalDate.class),LocalDate.MIN),
                Objects.requireNonNullElse(rs.getObject(8,LocalDate.class),LocalDate.MAX)), weekday);
    }

    @Override public boolean effectiveConflict(long id, LocalDate actual) {
        return Boolean.TRUE.equals(db.queryForObject("""
            WITH days AS (
                SELECT DISTINCT COALESCE(target_date,class_date) AS actual FROM schedule_overrides
                WHERE status='MOVED' AND (CAST(? AS date) IS NULL OR COALESCE(target_date,class_date)=?)
            ),
            """ + OCCURRENCES + """
            SELECT EXISTS (
                SELECT FROM events a JOIN events b ON a.actual=b.actual
                WHERE a.id=? AND (a.id<>b.id OR a.original<>b.original)
                  AND a.status<>'CANCELLED' AND b.status<>'CANCELLED'
                  AND (a.id=b.id OR (a.starts_at<b.ends_at AND b.starts_at<a.ends_at AND (
                    a.teacher_id=b.teacher_id OR a.group_name IS NULL OR b.group_name IS NULL
                    OR a.group_name=b.group_name OR lower(trim(a.room))=lower(trim(b.room))))))
            """,Boolean.class,actual,actual,id));
    }
}
