package ru.campus.portal.service;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class StructureService {
    private final JdbcTemplate db;
    private final AuditService audit;
    public StructureService(JdbcTemplate db, AuditService audit) { this.db = db; this.audit = audit; }

    public enum Kind { FACULTY, DEPARTMENT, PROGRAM }

    private static void admin(PortalUserDetails actor) {
        if (actor == null || !"ADMIN".equals(actor.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public Map<String,Object> list(PortalUserDetails actor) {
        admin(actor);
        return Map.of(
            "faculties", db.queryForList("SELECT id,name FROM faculties ORDER BY name,id"),
            "departments", db.queryForList("SELECT id,name,faculty_id AS \"facultyId\" FROM departments ORDER BY name,id"),
            "programs", db.queryForList("SELECT id,name,department_id AS \"departmentId\" FROM academic_programs ORDER BY name,id"),
            "groups", db.queryForList("SELECT id,group_name AS name,program_id AS \"programId\" FROM student_groups WHERE active ORDER BY group_name"));
    }

    @Transactional
    public long create(Kind kind,String name,Long parent,PortalUserDetails actor) {
        admin(actor);
        String label = name.strip();
        var ids = switch(kind) {
            case FACULTY -> db.queryForList("INSERT INTO faculties(name) VALUES (?) RETURNING id",Long.class,label);
            case DEPARTMENT -> db.queryForList("INSERT INTO departments(name,faculty_id) SELECT ?,id FROM faculties WHERE id=? RETURNING id",Long.class,label,parent);
            case PROGRAM -> db.queryForList("INSERT INTO academic_programs(name,department_id) SELECT ?,id FROM departments WHERE id=? RETURNING id",Long.class,label,parent);
        };
        if (ids.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Подразделение не найдено");
        audit.record(actor,kind+"_CREATED",kind.name(),ids.get(0),null,
                parent==null ? Map.of("name",label) : Map.of("name",label,"parentId",parent));
        return ids.get(0);
    }

    @Transactional
    public void link(long group,long program,PortalUserDetails actor) {
        admin(actor);
        var rows = db.queryForList("SELECT program_id,program_name FROM student_groups WHERE id=? AND active FOR UPDATE",group);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Активная группа не найдена");
        if (Long.valueOf(program).equals(rows.get(0).get("program_id"))) return;
        int changed = db.update("""
                UPDATE student_groups g SET program_id=p.id,program_name=p.name
                FROM academic_programs p WHERE p.id=? AND g.id=?
                """,program,group);
        if (changed!=1) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Программа не найдена");
        audit.record(actor,"GROUP_PROGRAM_LINKED","STUDENT_GROUP",group,rows.get(0),Map.of("programId",program));
    }
}
