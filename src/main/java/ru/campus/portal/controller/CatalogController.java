package ru.campus.portal.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.CatalogService;

@RestController
@RequestMapping("/api/admin/catalog")
public class CatalogController {
    private final CatalogService catalog;

    public CatalogController(CatalogService catalog) { this.catalog = catalog; }

    @GetMapping
    public Object courses(@AuthenticationPrincipal PortalUserDetails actor) {
        return catalog.courses(actor);
    }

    public record Change(@NotBlank @Size(max=160) String name, @Positive Long parentId) {}
    public record State(@NotNull Boolean active) {}

    @PutMapping("/{kind}/{id}")
    public Object change(@PathVariable String kind, @PathVariable long id,
                         @Valid @RequestBody Change input, @AuthenticationPrincipal PortalUserDetails actor) {
        catalog.change(actor,kind,id,input.name().strip(),input.parentId());
        return java.util.Map.of("updated",true);
    }

    @PatchMapping("/courses/{id}")
    public Object state(@PathVariable long id, @Valid @RequestBody State input,
                        @AuthenticationPrincipal PortalUserDetails actor) {
        catalog.state(actor,id,input.active());
        return input;
    }
}
