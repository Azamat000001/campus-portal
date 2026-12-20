package ru.campus.portal.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.campus.portal.model.Course;

@Repository
public class JdbcCourseRepository implements CourseRepository {
    private final JdbcTemplate db;

    public JdbcCourseRepository(JdbcTemplate db) {
        this.db = db;
    }

    @Override
    public List<Course> courses() {
        return db.query("""
            SELECT c.id,c.title,COALESCE(t.full_name,'Не назначен') teacher,c.credits,c.capacity,
                   (SELECT count(*) FROM enrollments e WHERE e.course_id=c.id) enrolled,c.description
            FROM courses c
            LEFT JOIN teachers t ON t.id=c.teacher_id
            WHERE c.active
            ORDER BY c.title
            """, JdbcCourseRepository::mapCourse);
    }

    @Override
    public Long addCourse(String title,long teacher,int credits,int capacity,String description) {
        return db.queryForObject("""
            INSERT INTO courses(title,teacher_id,credits,capacity,description) VALUES (?,?,?,?,?)
            RETURNING id
            """,Long.class,title,teacher,credits,capacity,description);
    }

    @Override
    public List<Map<String,Object>> teachers() {
        return db.queryForList("""
            SELECT id,full_name AS name
            FROM teachers
            ORDER BY full_name
            """);
    }

    @Override
    public Integer teacherCourseCount(long teacherId, long courseId) {
        return db.queryForObject("""
            SELECT count(*)
            FROM courses
            WHERE id=? AND teacher_id=?
            """,Integer.class,courseId,teacherId);
    }

    @Override
    public Integer countCourses() {
        return db.queryForObject("""
            SELECT count(*)
            FROM courses
            """,Integer.class);
    }

    @Override
    public Integer countTeachers() {
        return db.queryForObject("""
            SELECT count(*)
            FROM teachers
            """,Integer.class);
    }

    private static Course mapCourse(ResultSet rs, int row) throws SQLException {
        return new Course(rs.getLong("id"), rs.getString("title"), rs.getString("teacher"),
                rs.getInt("credits"), rs.getInt("capacity"), rs.getInt("enrolled"), rs.getString("description"));
    }
}
