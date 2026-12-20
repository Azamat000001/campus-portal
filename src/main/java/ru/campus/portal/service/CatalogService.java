package ru.campus.portal.service;

import ru.campus.portal.exception.ResourceNotFoundException;
import ru.campus.portal.exception.ValidationException;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import ru.campus.portal.repository.CatalogRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class CatalogService {
    private final CatalogRepository repository;
    private final AuditService audit;
    private final ScheduleService schedule;

    public CatalogService(CatalogRepository repository, AuditService audit, ScheduleService schedule) {
        this.repository = repository;
        this.audit = audit;
        this.schedule = schedule;
    }

    private static void admin(PortalUserDetails actor) {
        if (actor == null || !actor.enabled() || !"ADMIN".equals(actor.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    public List<Map<String,Object>> courses(PortalUserDetails actor) {
        admin(actor);
        return repository.courses();
    }

    @Transactional
    public void state(PortalUserDetails actor,long id,boolean active) {
        admin(actor);
        schedule.lockSchedule();
        var rows = repository.lockCourse(id);
        if (rows.isEmpty()) throw new ResourceNotFoundException();
        if (Boolean.valueOf(active).equals(rows.get(0).get("active"))) return;
        repository.setActive(active, id);
        if (active) schedule.validateTeacherChange(id);
        audit.record(actor,active?"COURSE_RESTORED":"COURSE_DEACTIVATED","COURSE",id,rows.get(0),Map.of("active",active));
    }

    @Transactional
    public void change(PortalUserDetails actor,String kind,long id,String name,Long parent) {
        admin(actor);
        if (name.isBlank() || ("faculties".equals(kind) != (parent == null)) ||
                ("programs".equals(kind) && name.length() > 120)) {
            throw new ValidationException();
        }
        String table = switch (kind) {
            case "faculties" -> "faculties";
            case "departments" -> "departments";
            case "programs" -> "academic_programs";
            default -> throw new ResourceNotFoundException();
        };
        var rows = repository.lockCatalogRow(table,id);
        if (rows.isEmpty()) throw new ResourceNotFoundException();
        int updated = switch (kind) {
            case "faculties" -> repository.updateFaculty(name, id);
            case "departments" -> repository.updateDepartment(name, parent, id);
            default -> repository.updateProgram(name, parent, id);
        };
        if (updated == 0) throw new ResourceNotFoundException();
        if ("programs".equals(kind)) repository.updateGroupProgramName(name, id);
        audit.record(actor,"CATALOG_UPDATED",table,id,rows.get(0),
                parent == null ? Map.of("name",name) : Map.of("name",name,"parentId",parent));
    }
}
