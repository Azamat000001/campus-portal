package ru.campus.portal.controller;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.AuditService;
import ru.campus.portal.service.NotificationService;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final NotificationService notifications;
    private final AuditService audit;
    public NotificationController(NotificationService notifications,AuditService audit){this.notifications=notifications;this.audit=audit;}
    @GetMapping public Object list(@AuthenticationPrincipal PortalUserDetails user,@RequestParam(defaultValue="30") int limit){return notifications.list(user.id(),limit);}
    @GetMapping("/unread-count") public Object unread(@AuthenticationPrincipal PortalUserDetails user){return Map.of("count",notifications.unreadCount(user.id()));}
    @PatchMapping("/{id}/read") public Object read(@PathVariable long id,@AuthenticationPrincipal PortalUserDetails user){if(!notifications.markRead(user.id(),id))throw new ResponseStatusException(HttpStatus.NOT_FOUND);return Map.of("read",true);}
    @PatchMapping("/read-all") public Object readAll(@AuthenticationPrincipal PortalUserDetails user){return Map.of("updated",notifications.markAllRead(user.id()));}
    @GetMapping("/audit") public Object audit(@RequestParam(defaultValue="100") int limit,@AuthenticationPrincipal PortalUserDetails user){if(!"ADMIN".equals(user.role()))throw new ResponseStatusException(HttpStatus.FORBIDDEN);return audit.recent(limit);}
}
