package ru.campus.portal.controller;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TeacherDashboardTest {
    private PortalUserDetails principal(String role) {
        return new PortalUserDetails(52, "test", "x", role, 17, "Test", null, true);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "STUDENT"})
    void rejectsOtherRoles(String role) {
        var service = mock(DashboardService.class);
        var controller = new DashboardController(service);
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> controller.teacher(principal(role))).getStatusCode().value());
        verifyNoInteractions(service);
    }

    @Test void separatesTeacherAndAccountIdentifiers() {
        var db = mock(JdbcTemplate.class);
        var notices = mock(NotificationService.class);
        var schedule = mock(ScheduleService.class);
        var controller = new DashboardController(new DashboardService(new ru.campus.portal.repository.JdbcDashboardRepository(db), null, notices, schedule));
        var teacher = principal("TEACHER");
        List<Map<String,Object>> courses = List.of(Map.of("id", 9, "title", "Math", "enrolled", 3));
        when(db.queryForList(contains("c.teacher_id=?"), eq(17L))).thenReturn(courses);
        when(db.queryForObject(contains("DISTINCT"), eq(Long.class), eq(17L))).thenReturn(3L);
        when(db.queryForObject(contains("assignment_submissions"), eq(Long.class), eq(17L))).thenReturn(2L);
        assertEquals(Map.of("courses", courses, "students", 3L, "pending", 2L,
                "upcoming", List.of(), "notifications", List.of()), controller.teacher(teacher));
        verify(notices).list(52L, 5);
        verify(schedule, atLeastOnce()).week(eq(teacher), any(), isNull());
    }
}
