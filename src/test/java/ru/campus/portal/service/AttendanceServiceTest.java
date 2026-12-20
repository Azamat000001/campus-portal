package ru.campus.portal.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AttendanceServiceTest {
    private final JdbcTemplate db = mock(JdbcTemplate.class);
    private final AttendanceService service = new AttendanceService(new ru.campus.portal.repository.JdbcAttendanceRepository(db), null, null);
    private final AttendanceService.Entry mark = new AttendanceService.Entry(1, "PRESENT", "");
    private final LocalDate monday = LocalDate.of(2025, 1, 6);
    private final PortalUserDetails teacher = new PortalUserDetails(4,"t","x","TEACHER",2,"T","",true);

    @Test void rejectsDuplicateStudentsAndOversizedNotes() {
        assertThrows(ResponseStatusException.class, () -> AttendanceService.validateEntries(List.of(mark, mark)));
        assertThrows(ResponseStatusException.class, () -> AttendanceService.validateEntries(
                List.of(new AttendanceService.Entry(1, "LATE", "x".repeat(501)))));
    }

    @Test void cancelledLessonCannotBeMarked() {
        when(db.queryForList(contains("FROM schedule s"), eq(3L)))
                .thenReturn(List.of(Map.of("teacher_id",2L,"day_of_week", 1)));
        when(db.queryForList(contains("FROM schedule_overrides"), eq(3L), eq(monday), eq(monday), eq(monday)))
                .thenReturn(List.of(Map.of("status", "CANCELLED", "class_date",java.sql.Date.valueOf(monday))));
        var ex = assertThrows(ResponseStatusException.class,
                () -> service.save(2, 3, monday, List.of(mark), teacher));
        assertEquals(409, ex.getStatusCode().value());
    }

    @Test void wrongWeekdayRejectsRoster() {
        when(db.queryForList(contains("FROM schedule s"), eq(3L)))
                .thenReturn(List.of(Map.of("teacher_id",2L,"day_of_week", 2)));
        var ex = assertThrows(ResponseStatusException.class, () -> service.roster(2, 3, monday));
        assertEquals(409, ex.getStatusCode().value());
    }

    @Test void substituteCanOnlyMarkActualDateAndOriginalTeacherCannotMarkIt() {
        var target=monday.plusDays(8);
        when(db.queryForList(contains("FROM schedule s"),eq(3L))).thenReturn(List.of(
                Map.of("teacher_id",2L,"day_of_week",1,"offering_id",8L,
                       "starts_on",java.sql.Date.valueOf(monday),"ends_on",java.sql.Date.valueOf(target))));
        when(db.queryForList(contains("FROM schedule_overrides"),eq(3L),any(),any(),any()))
                .thenReturn(List.of(Map.of("class_date",java.sql.Date.valueOf(monday),"target_date",java.sql.Date.valueOf(target),
                        "substitute_teacher_id",9L,"status","MOVED")));
        assertEquals(403,assertThrows(ResponseStatusException.class,()->service.roster(2,3,target)).getStatusCode().value());
        assertEquals(409,assertThrows(ResponseStatusException.class,()->service.roster(9,3,monday)).getStatusCode().value());
        service.roster(9,3,target);
        verify(db).queryForList(contains("FROM offering_enrollments"),eq(3L),eq(monday),eq(8L));
    }

    @Test void cancelledLessonCannotSpecifyTransfer() {
        var req=new ScheduleService.OverrideRequest(monday,"CANCELLED",null,null,null,"",monday.plusDays(1),4L);
        assertThrows(ResponseStatusException.class,()->ScheduleService.validateTransfer(req));
    }
}
