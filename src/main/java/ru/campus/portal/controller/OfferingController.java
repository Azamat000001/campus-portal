package ru.campus.portal.controller;

import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.OfferingService;
import ru.campus.portal.service.GpaService;

@RestController
@RequestMapping("/api/offerings")
public class OfferingController {
    private final OfferingService service;

    private final GpaService gpa;
    public OfferingController(OfferingService service,GpaService gpa) { this.service = service; this.gpa = gpa; }

    @GetMapping("/gpa")
    public GpaService.Result mine(@AuthenticationPrincipal PortalUserDetails user) { return gpa.mine(user); }

    @GetMapping("/{id}/history")
    public List<Map<String,Object>> history(@PathVariable long id,@AuthenticationPrincipal PortalUserDetails user) {
        return service.history(id,user);
    }

    @GetMapping
    public List<OfferingService.Offering> list(@AuthenticationPrincipal PortalUserDetails user) {
        return service.list(user);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Long> create(@Valid @RequestBody OfferingService.Input input,
                                   @AuthenticationPrincipal PortalUserDetails user) {
        return Map.of("id", service.create(input,user));
    }

    @PostMapping("/{id}/enrollments")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Long> enroll(@PathVariable long id, @Valid @RequestBody OfferingService.Enrollment input,
                                   @AuthenticationPrincipal PortalUserDetails user) {
        return Map.of("id", service.enroll(id,input,user));
    }

    @GetMapping("/{id}/roster")
    public List<OfferingService.StudentRow> roster(@PathVariable long id, @AuthenticationPrincipal PortalUserDetails user) {
        return service.roster(id,user);
    }

    @PutMapping("/{id}/grades")
    public Map<String,Long> grade(@PathVariable long id, @Valid @RequestBody OfferingService.Mark input,
                                  @AuthenticationPrincipal PortalUserDetails user) {
        return Map.of("id", service.grade(id,input,user));
    }
}
