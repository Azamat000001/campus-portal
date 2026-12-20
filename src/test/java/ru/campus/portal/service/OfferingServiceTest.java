package ru.campus.portal.service;

import jakarta.validation.Validation;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OfferingServiceTest {
    private final JdbcTemplate db = mock(JdbcTemplate.class);
    private final AuditService audit = mock(AuditService.class);
    private final OfferingService service = new OfferingService(new ru.campus.portal.repository.JdbcOfferingRepository(db),audit);
    private final OfferingService.Enrollment student = new OfferingService.Enrollment(14);
    private final OfferingService.Mark mark = new OfferingService.Mark(10,"Exam",BigDecimal.ZERO);

    private PortalUserDetails actor(String role) {
        return new PortalUserDetails(100,"test","x",role,7,"Test",null,true);
    }

    @Test void rejectsUnauthorizedWritesBeforeDatabase() {
        assertThrows(ResponseStatusException.class, () -> service.create(
                new OfferingService.Input(1,2,3,4,1,3,10),actor("TEACHER")));
        assertThrows(ResponseStatusException.class, () -> service.enroll(1,student,actor("STUDENT")));
        assertThrows(ResponseStatusException.class, () -> service.grade(1,mark,actor("ADMIN")));
        verifyNoInteractions(db,audit);
    }

    @Test void lockedFullSectionDoesNotEnroll() {
        when(db.queryForList(contains("FOR UPDATE"),eq(Integer.class),eq(1L))).thenReturn(List.of(2));
        when(db.queryForObject(contains("COUNT(*)"),eq(Long.class),eq(1L))).thenReturn(2L);
        assertEquals(409,assertThrows(ResponseStatusException.class,
                () -> service.enroll(1,student,actor("ADMIN"))).getStatusCode().value());
        var order = inOrder(db);
        order.verify(db).queryForList(contains("FOR UPDATE"),eq(Integer.class),eq(1L));
        order.verify(db).queryForObject(contains("COUNT(*)"),eq(Long.class),eq(1L));
        verifyNoMoreInteractions(db);
        verifyNoInteractions(audit);
    }

    @Test void wrongGroupDoesNotEnroll() {
        when(db.queryForList(contains("FOR UPDATE"),eq(Integer.class),eq(1L))).thenReturn(List.of(5));
        when(db.queryForObject(contains("COUNT(*)"),eq(Long.class),eq(1L))).thenReturn(0L);
        assertEquals(400,assertThrows(ResponseStatusException.class,
                () -> service.enroll(1,student,actor("ADMIN"))).getStatusCode().value());
        verify(db).queryForList(contains("s.student_group_id=o.student_group_id"),eq(Long.class),eq(1L),eq(14L));
        verifyNoInteractions(audit);
    }

    @Test void noMatchingEnrollmentOrTeacherIsForbidden() {
        assertEquals(403,assertThrows(ResponseStatusException.class,
                () -> service.grade(1,mark,actor("TEACHER"))).getStatusCode().value());
        verifyNoInteractions(audit);
    }

    @Test void zeroScoreUsesTeacherPersonIdAndAudits() {
        var teacher = actor("TEACHER");
        when(db.queryForList(contains("o.teacher_id=?"),eq(Long.class),eq("Exam"),eq(BigDecimal.ZERO),
                eq(1L),eq(7L),eq(10L))).thenReturn(List.of(20L));
        assertEquals(20L,service.grade(1,mark,teacher));
        verify(audit).record(teacher,"OFFERING_GRADED","OFFERING_GRADE",20L,null,mark);
    }

    @Test void scoreMatchesDatabasePrecision() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertTrue(validator.validate(mark).isEmpty());
            assertTrue(validator.validate(new OfferingService.Mark(10,"Exam",new BigDecimal("100.00"))).isEmpty());
            for (String invalid : List.of("0.001","100.01","-1")) {
                assertFalse(validator.validate(new OfferingService.Mark(10,"Exam",new BigDecimal(invalid))).isEmpty());
            }
            assertFalse(validator.validate(new OfferingService.Mark(10,"Exam",null)).isEmpty());
        }
    }
}
