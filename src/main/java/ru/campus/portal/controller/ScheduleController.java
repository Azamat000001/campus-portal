package ru.campus.portal.controller;

import java.time.LocalDate;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.ScheduleService;

@RestController
@RequestMapping("/api/schedule")
public class ScheduleController {
    private final ScheduleService schedule;
    public ScheduleController(ScheduleService schedule){this.schedule=schedule;}
    @GetMapping("/week") public Object week(@RequestParam(defaultValue="") String from,@RequestParam(required=false) String group,@AuthenticationPrincipal PortalUserDetails user){return schedule.week(user,from.isBlank()?LocalDate.now():LocalDate.parse(from),group);}
    @PostMapping @ResponseStatus(HttpStatus.CREATED) public Object create(@RequestBody ScheduleService.PatternRequest req,@AuthenticationPrincipal PortalUserDetails user){requireAdmin(user);return Map.of("id",schedule.create(req,user));}
    @PutMapping("/{id}") public Object update(@PathVariable long id,@RequestBody ScheduleService.PatternRequest req,@AuthenticationPrincipal PortalUserDetails user){requireAdmin(user);schedule.update(id,req,user);return Map.of("updated",true);}
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void delete(@PathVariable long id,@AuthenticationPrincipal PortalUserDetails user){requireAdmin(user);schedule.delete(id,user);}
    @PostMapping("/{id}/overrides") public Object override(@PathVariable long id,@RequestBody ScheduleService.OverrideRequest req,@AuthenticationPrincipal PortalUserDetails user){requireAdmin(user);schedule.override(id,req,user);return Map.of("updated",true);}
    private void requireAdmin(PortalUserDetails user){if(!"ADMIN".equals(user.role()))throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN);}
}
