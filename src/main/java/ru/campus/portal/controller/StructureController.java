package ru.campus.portal.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.StructureService;

@RestController
@RequestMapping("/api/admin/structure")
public class StructureController {
    private final StructureService service;
    public StructureController(StructureService service) { this.service = service; }

    public record Name(@NotBlank @Size(max=160) String name) {}
    public record Department(@NotBlank @Size(max=160) String name, @Positive long facultyId) {}
    public record Program(@NotBlank @Size(max=120) String name, @Positive long departmentId) {}
    public record Link(@Positive long programId) {}

    @GetMapping
    public Object list(@AuthenticationPrincipal PortalUserDetails actor) { return service.list(actor); }

    @PostMapping("/faculties") @ResponseStatus(HttpStatus.CREATED)
    public Object faculty(@Valid @RequestBody Name input,@AuthenticationPrincipal PortalUserDetails actor) {
        return Map.of("id",service.create(StructureService.Kind.FACULTY,input.name(),null,actor));
    }

    @PostMapping("/departments") @ResponseStatus(HttpStatus.CREATED)
    public Object department(@Valid @RequestBody Department input,@AuthenticationPrincipal PortalUserDetails actor) {
        return Map.of("id",service.create(StructureService.Kind.DEPARTMENT,input.name(),input.facultyId(),actor));
    }

    @PostMapping("/programs") @ResponseStatus(HttpStatus.CREATED)
    public Object program(@Valid @RequestBody Program input,@AuthenticationPrincipal PortalUserDetails actor) {
        return Map.of("id",service.create(StructureService.Kind.PROGRAM,input.name(),input.departmentId(),actor));
    }

    @PutMapping("/groups/{id}")
    public Object link(@PathVariable long id,@Valid @RequestBody Link input,@AuthenticationPrincipal PortalUserDetails actor) {
        service.link(id,input.programId(),actor);
        return Map.of("id",id,"programId",input.programId());
    }
}
