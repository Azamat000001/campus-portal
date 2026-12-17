package ru.campus.portal.controller;

import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.RecoveryService;

@RestController
public class RecoveryController {
    private final RecoveryService recovery;

    public RecoveryController(RecoveryService recovery) { this.recovery = recovery; }

    @PostMapping("/api/admin/students/{id}/recovery")
    public ResponseEntity<Map<String,String>> issue(@PathVariable long id, @AuthenticationPrincipal PortalUserDetails actor) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("token", recovery.issue(id, actor)));
    }

    @PostMapping("/api/auth/recovery")
    public ResponseEntity<Void> reset(@RequestBody Reset request) {
        recovery.consume(request.token(), request.password());
        return ResponseEntity.noContent().build();
    }

    public record Reset(String token, String password) {}
}
