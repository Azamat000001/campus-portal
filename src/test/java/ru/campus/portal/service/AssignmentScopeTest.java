package ru.campus.portal.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AssignmentScopeTest {
    private final JdbcTemplate db=mock(JdbcTemplate.class);
    private final SafeUploadService files=mock(SafeUploadService.class);
    private final AssignmentService service=new AssignmentService(new ru.campus.portal.repository.JdbcAssignmentRepository(db),files,null,null);

    @Test void rejectsAmbiguousCourseAndOfferingBeforeStorage(){
        var actor=new PortalUserDetails(2,"teacher","x","TEACHER",5,"T","",true);
        var error=assertThrows(ResponseStatusException.class,()->service.create(1L,2L,true,true,
                BigDecimal.TEN,"Task",null,null,null,actor));
        assertEquals(400,error.getStatusCode().value());
        verifyNoInteractions(files,db);
    }

    @Test void rejectsOtherStudentsFileBeforeStorage(){
        var actor=new PortalUserDetails(2,"student","x","STUDENT",5,"S","",true);
        when(db.queryForList(contains("FROM assignment_submissions"),eq(3L)))
                .thenReturn(List.of(Map.of("student_id",8L)));
        var error=assertThrows(ResponseStatusException.class,()->service.submissionFile(3L,actor));
        assertEquals(403,error.getStatusCode().value());
        verifyNoInteractions(files);
    }

    @Test void boundsScoresToAssignmentMaximum(){
        AssignmentService.validateScore(0,BigDecimal.TEN);
        AssignmentService.validateScore(10,BigDecimal.TEN);
        for(double score:new double[]{10.01,9.999,-1,Double.NaN,Double.POSITIVE_INFINITY})
            assertThrows(ResponseStatusException.class,()->AssignmentService.validateScore(score,BigDecimal.TEN));
    }

    @Test void disallowsUnmanagedPaths(){
        var storage=new SafeUploadService("target/uploads");
        assertThrows(ResponseStatusException.class,()->storage.resolve("assignments/../../private.txt"));
        assertThrows(ResponseStatusException.class,()->storage.resolve("external/report.pdf"));
    }
}
