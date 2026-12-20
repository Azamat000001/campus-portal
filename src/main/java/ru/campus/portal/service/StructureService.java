package ru.campus.portal.service;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import ru.campus.portal.repository.StructureRepository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class StructureService {
    private final StructureRepository repository;
    private final AuditService audit;
    public StructureService(StructureRepository repository, AuditService audit) { this.repository = repository; this.audit = audit; }

    public enum Kind { FACULTY, DEPARTMENT, PROGRAM }

    private static void admin(PortalUserDetails actor) {
        if (actor == null || !"ADMIN".equals(actor.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public Map<String,Object> list(PortalUserDetails actor) {
        admin(actor);
        return Map.of(
            "faculties", repository.faculties(),
            "departments", repository.departments(),
            "programs", repository.programs(),
            "groups", repository.groups());
    }

    @Transactional
    public long create(Kind kind,String name,Long parent,PortalUserDetails actor) {
        admin(actor);
        String label = name.strip();
        var ids = switch(kind) {
            case FACULTY -> repository.createFaculty(label);
            case DEPARTMENT -> repository.createDepartment(label, parent);
            case PROGRAM -> repository.createProgram(label, parent);
        };
        if (ids.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Подразделение не найдено");
        audit.record(actor,kind+"_CREATED",kind.name(),ids.get(0),null,
                parent==null ? Map.of("name",label) : Map.of("name",label,"parentId",parent));
        return ids.get(0);
    }

    @Transactional
    public void link(long group,long program,PortalUserDetails actor) {
        admin(actor);
        var rows = repository.lockGroup(group);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Активная группа не найдена");
        if (Long.valueOf(program).equals(rows.get(0).get("program_id"))) return;
        int changed = repository.linkGroup(program, group);
        if (changed!=1) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Программа не найдена");
        audit.record(actor,"GROUP_PROGRAM_LINKED","STUDENT_GROUP",group,rows.get(0),Map.of("programId",program));
    }
}
