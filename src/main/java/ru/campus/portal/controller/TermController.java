package ru.campus.portal.controller;

import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.TermService;

@RestController
@RequestMapping("/api/admin/terms")
public class TermController {
    private final TermService terms;

    public TermController(TermService terms) { this.terms = terms; }

    @GetMapping
    public TermService.Catalog list(@AuthenticationPrincipal PortalUserDetails actor) {
        requireAdmin(actor);
        return terms.list();
    }

    @PostMapping("/years")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Long> year(@Valid @RequestBody TermService.YearInput input,
                                 @AuthenticationPrincipal PortalUserDetails actor) {
        requireAdmin(actor);
        return Map.of("id", terms.createYear(input, actor));
    }

    @PostMapping("/semesters")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Long> semester(@Valid @RequestBody TermService.SemesterInput input,
                                     @AuthenticationPrincipal PortalUserDetails actor) {
        requireAdmin(actor);
        return Map.of("id", terms.createSemester(input, actor));
    }

    private static void requireAdmin(PortalUserDetails actor) {
        if (actor == null || !"ADMIN".equals(actor.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
}
