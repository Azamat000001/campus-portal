package ru.campus.portal.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.LegacyHistoryService;

@RestController
@RequestMapping("/api/admin/history")
public class LegacyHistoryController {
    private final LegacyHistoryService service;
    public LegacyHistoryController(LegacyHistoryService service) { this.service = service; }

    @GetMapping("/students/{studentId}")
    public LegacyHistoryService.Review review(@PathVariable long studentId,
            @AuthenticationPrincipal PortalUserDetails user) {
        return service.review(studentId,user);
    }

    @PostMapping("/confirm")
    @ResponseStatus(HttpStatus.CREATED)
    public LegacyHistoryService.Mapping confirm(@Valid @RequestBody LegacyHistoryService.Confirmation input,
            @AuthenticationPrincipal PortalUserDetails user) {
        return service.confirm(input,user);
    }
}
