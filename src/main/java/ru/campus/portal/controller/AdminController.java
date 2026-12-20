package ru.campus.portal.controller;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.AdminQueryService;
import ru.campus.portal.service.AttendanceService;
import ru.campus.portal.service.AuditService;
import ru.campus.portal.service.NotificationService;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final AdminQueryService queries;
    private final AttendanceService attendance;
    private final NotificationService notifications;
    private final AuditService audit;

    public AdminController(AdminQueryService queries, AttendanceService attendance,
                           NotificationService notifications, AuditService audit) {
        this.queries = queries;
        this.attendance = attendance;
        this.notifications = notifications;
        this.audit = audit;
    }

    @GetMapping("/finance")
    public Object finance() {
        return queries.finance();
    }

    @GetMapping("/attendance/summary")
    public Object attendanceSummary() {
        return attendance.adminSummary();
    }

    @GetMapping("/groups")
    public Object groups() {
        return queries.groups();
    }

    @PostMapping("/announcements")
    public Object announce(@RequestBody Announcement req, @AuthenticationPrincipal PortalUserDetails actor) {
        if (req.title() == null || req.title().isBlank() || req.message() == null || req.message().isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Укажите заголовок и текст объявления");
        String audience = req.audience() == null ? "ALL" : req.audience().toUpperCase(Locale.ROOT);
        if (!List.of("ALL", "STUDENTS", "TEACHERS").contains(audience))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Недопустимая аудитория");
        notifications.announce(req.title().trim(), req.message().trim(), audience, actor.id());
        audit.record(actor, "ANNOUNCEMENT_CREATED", "NOTIFICATION", null, null,
                Map.of("title", req.title().trim(), "audience", audience));
        return Map.of("created", true);
    }

    public record Announcement(String title, String message, String audience) {}
}
