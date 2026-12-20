package ru.campus.portal.service;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import ru.campus.portal.model.PortalUserDetails;

class GradeWorkflowServiceTest {
    @Test void publishesGradeAndCreatesAuditAndNotification() {
        JdbcTemplate db=mock(JdbcTemplate.class); PortalService portal=mock(PortalService.class);
        AuditService audit=mock(AuditService.class); NotificationService notifications=mock(NotificationService.class);
        when(db.queryForList(anyString(),any(),any(),any())).thenReturn(List.of());
        when(db.queryForMap(anyString(),any(),any(),any())).thenReturn(Map.of("id",44L,"score",90.0,"assessment","Exam"));
        PortalUserDetails actor=new PortalUserDetails(8,"teacher","x","TEACHER",3,"Teacher",null,true);
        new GradeWorkflowService(new ru.campus.portal.repository.JdbcLegacyGradeRepository(db),portal,audit,notifications).set(2,5,90,"Exam",actor);
        verify(portal).grade(2,5,90,"Exam"); verify(audit).record(eq(actor),eq("GRADE_CREATED"),eq("GRADE"),eq(44L),isNull(),any());
        verify(notifications).forStudent(eq(2L),eq("NEW_GRADE"),eq("Новая оценка"),contains("90"),eq("/grades"),eq("GRADE"),eq(44L),eq(8L));
    }
}
