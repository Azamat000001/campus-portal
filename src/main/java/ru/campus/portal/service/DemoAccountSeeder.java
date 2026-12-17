package ru.campus.portal.service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@org.springframework.context.annotation.Profile("demo & !prod & !production & !staging")
public class DemoAccountSeeder implements ApplicationRunner {
    private final JdbcTemplate db;
    private final PasswordEncoder passwords;
    public DemoAccountSeeder(JdbcTemplate db, PasswordEncoder passwords) { this.db = db; this.passwords = passwords; }

    @Override public void run(ApplicationArguments args) {
        List<Map<String,Object>> students = db.queryForList("SELECT id,admission_year,group_number,student_number FROM students ORDER BY group_number,student_number");
        for (Map<String,Object> s : students) {
            long id = ((Number)s.get("id")).longValue();
            int year = ((Number)s.get("admission_year")).intValue();
            int group = ((Number)s.get("group_number")).intValue();
            int number = ((Number)s.get("student_number")).intValue();
            if (year < 0 || year > 99 || group < 0 || group > 99 || number < 0 || number > 99)
                throw new IllegalStateException("Год, номер группы и номер студента должны помещаться в две цифры");
            String username = String.format(Locale.ROOT, "%02d%02d%02d", year, group, number);
            Integer exists = db.queryForObject("SELECT count(*) FROM user_accounts WHERE student_id=?", Integer.class, id);
            if (exists != null && exists > 0) db.update("UPDATE user_accounts SET username=? WHERE student_id=? AND username<>?", username, id, username);
            else add(username, "Campus123!", "STUDENT", id, null);
        }
        List<Map<String,Object>> teachers = db.queryForList("SELECT id,email FROM teachers");
        for (Map<String,Object> t : teachers) {
            long id = ((Number)t.get("id")).longValue();
            String alias = String.valueOf(t.get("email")).split("@")[0].replaceAll("[^a-zA-Z0-9._-]", "").toLowerCase(Locale.ROOT);
            add("teacher." + alias, "Teach123!", "TEACHER", null, id);
        }
        add("admin", "Admin123!", "ADMIN", null, null);
    }

    private void add(String username, String rawPassword, String role, Long studentId, Long teacherId) {
        Integer count = db.queryForObject("SELECT count(*) FROM user_accounts WHERE username=?", Integer.class, username);
        if (count != null && count > 0) return;
        db.update("INSERT INTO user_accounts(username,password_hash,role,student_id,teacher_id) VALUES (?,?,?,?,?)",
                username, passwords.encode(rawPassword), role, studentId, teacherId);
    }
}

