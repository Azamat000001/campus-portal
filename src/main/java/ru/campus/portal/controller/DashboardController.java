package ru.campus.portal.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.DashboardService;

@RestController @RequestMapping("/api/dashboard")
public class DashboardController {
    private final DashboardService dashboard;
    public DashboardController(DashboardService dashboard){this.dashboard=dashboard;}
    @GetMapping("/student") public Object student(@AuthenticationPrincipal PortalUserDetails user){if(!"STUDENT".equals(user.role()))throw new ResponseStatusException(HttpStatus.FORBIDDEN);return dashboard.student(user.personId(),user);}

    @GetMapping("/teacher")
    public Object teacher(@AuthenticationPrincipal PortalUserDetails user) {
        if (user == null || !"TEACHER".equals(user.role())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return dashboard.teacher(user);
    }
}
