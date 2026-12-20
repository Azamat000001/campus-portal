package ru.campus.portal.service;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StructureServiceTest {
    private final JdbcTemplate db = mock(JdbcTemplate.class);
    private final AuditService audit = mock(AuditService.class);
    private final StructureService service = new StructureService(new ru.campus.portal.repository.JdbcStructureRepository(db),audit);
    private final PortalUserDetails admin = new PortalUserDetails(1,"a","x","ADMIN",0,"Admin",null,true);

    @Test void teacherCannotChangeOrListStructure() {
        var teacher = new PortalUserDetails(2,"b","x","TEACHER",3,"Teacher",null,true);
        assertThrows(ResponseStatusException.class, () -> service.list(teacher));
        assertThrows(ResponseStatusException.class, () -> service.link(1,2,teacher));
        assertThrows(ResponseStatusException.class, () -> service.create(StructureService.Kind.FACULTY,"Test",null,teacher));
        verifyNoInteractions(db,audit);
    }

    @Test void absentParentRejectsInsert() {
        assertThrows(ResponseStatusException.class, () -> service.create(StructureService.Kind.PROGRAM,"Test",2L,admin));
        verifyNoInteractions(audit);
    }

    @Test void linkPreservesPreviousValueInAudit() {
        Map<String,Object> old = Map.of("program_id",3L);
        when(db.queryForList(contains("FOR UPDATE"),eq(1L))).thenReturn(List.of(old));
        when(db.update(contains("program_name=p.name"),eq(4L),eq(1L))).thenReturn(1);
        service.link(1,4,admin);
        verify(audit).record(admin,"GROUP_PROGRAM_LINKED","STUDENT_GROUP",1L,old,Map.of("programId",4L));
    }
}
