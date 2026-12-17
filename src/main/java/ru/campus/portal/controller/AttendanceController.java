package ru.campus.portal.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.AttendanceService;

@RestController
@RequestMapping("/api/attendance")
public class AttendanceController {
    private final AttendanceService attendance;
    public AttendanceController(AttendanceService attendance){this.attendance=attendance;}
    @GetMapping("/teacher/courses") public Object teacherCourses(@AuthenticationPrincipal PortalUserDetails user){requireTeacher(user);return attendance.teacherCourses(user.personId());}
    @GetMapping("/roster") public Object roster(@RequestParam long scheduleId,@RequestParam LocalDate date,@AuthenticationPrincipal PortalUserDetails user){requireTeacher(user);return attendance.roster(user.personId(),scheduleId,date);}
    @PutMapping("/batch") public Object save(@RequestBody BatchRequest request,@AuthenticationPrincipal PortalUserDetails user){requireTeacher(user);if(request.date()==null||request.entries()==null||request.entries().isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Укажите дату и отметки студентов");return Map.of("saved",attendance.save(user.personId(),request.scheduleId(),request.date(),request.entries(),user));}
    @GetMapping("/students/{studentId}/summary") public Object summary(@PathVariable long studentId,@AuthenticationPrincipal PortalUserDetails user){ownOrStaff(user,studentId);return attendance.summary(studentId);}
    @GetMapping("/students/{studentId}/history") public Object history(@PathVariable long studentId,@RequestParam(defaultValue="50") int limit,@AuthenticationPrincipal PortalUserDetails user){ownOrStaff(user,studentId);return attendance.history(studentId,limit);}
    private void requireTeacher(PortalUserDetails user){if(!"TEACHER".equals(user.role()))throw new ResponseStatusException(HttpStatus.FORBIDDEN);}
    private void ownOrStaff(PortalUserDetails user,long id){if(!"ADMIN".equals(user.role())&&(!"STUDENT".equals(user.role())||user.personId()!=id))throw new ResponseStatusException(HttpStatus.FORBIDDEN);}
    public record BatchRequest(long scheduleId,LocalDate date,List<AttendanceService.Entry> entries){}
}
