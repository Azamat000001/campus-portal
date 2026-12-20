package ru.campus.portal.service;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class CatalogService {
    private final JdbcTemplate db;
    private final AuditService audit;
    private final ScheduleService schedule;

    public CatalogService(JdbcTemplate db, AuditService audit, ScheduleService schedule) {
        this.db = db;
        this.audit = audit;
        this.schedule = schedule;
    }

    private static void admin(PortalUserDetails actor) {
        if (actor == null || !actor.enabled() || !"ADMIN".equals(actor.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    public List<Map<String,Object>> courses(PortalUserDetails actor) {
        admin(actor);
        return db.queryForList("""
                SELECT id,title,teacher_id AS "teacherId",credits,capacity,description,active
                FROM courses ORDER BY active DESC,title,id
                """);
    }

    @Transactional
    public void state(PortalUserDetails actor,long id,boolean active) {
        admin(actor);
        schedule.lockSchedule();
        var rows = db.queryForList("SELECT active FROM courses WHERE id=? FOR UPDATE",id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (Boolean.valueOf(active).equals(rows.get(0).get("active"))) return;
        db.update("UPDATE courses SET active=? WHERE id=?",active,id);
        if (active) schedule.validateTeacherChange(id);
        audit.record(actor,active?"COURSE_RESTORED":"COURSE_DEACTIVATED","COURSE",id,rows.get(0),Map.of("active",active));
    }

    @Transactional
    public void change(PortalUserDetails actor,String kind,long id,String name,Long parent) {
        admin(actor);
        if (name.isBlank() || ("faculties".equals(kind) != (parent == null)) ||
                ("programs".equals(kind) && name.length() > 120)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        String table = switch (kind) {
            case "faculties" -> "faculties";
            case "departments" -> "departments";
            case "programs" -> "academic_programs";
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        };
        var rows = db.queryForList("SELECT * FROM " + table + " WHERE id=? FOR UPDATE",id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        int updated = switch (kind) {
            case "faculties" -> db.update("UPDATE faculties SET name=? WHERE id=?",name,id);
            case "departments" -> db.update("UPDATE departments SET name=?,faculty_id=? WHERE id=? AND EXISTS (SELECT 1 FROM faculties WHERE id=?)",name,parent,id,parent);
            default -> db.update("UPDATE academic_programs SET name=?,department_id=? WHERE id=? AND EXISTS (SELECT 1 FROM departments WHERE id=?)",name,parent,id,parent);
        };
        if (updated == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if ("programs".equals(kind)) db.update("UPDATE student_groups SET program_name=? WHERE program_id=?",name,id);
        audit.record(actor,"CATALOG_UPDATED",table,id,rows.get(0),
                parent == null ? Map.of("name",name) : Map.of("name",name,"parentId",parent));
    }
}
