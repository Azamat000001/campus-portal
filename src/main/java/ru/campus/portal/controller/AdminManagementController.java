package ru.campus.portal.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.AdminManagementService;

@RestController @RequestMapping("/api/admin")
public class AdminManagementController {
    private final AdminManagementService management;
    public AdminManagementController(AdminManagementService management){this.management=management;}
    @PostMapping("/students") @ResponseStatus(HttpStatus.CREATED) public Object createStudent(@Valid @RequestBody StudentBody req,@AuthenticationPrincipal PortalUserDetails actor){return management.createStudent(req.toInput(),actor);}
    @PutMapping("/students/{id}") public Object updateStudent(@PathVariable long id,@Valid @RequestBody StudentBody req,@AuthenticationPrincipal PortalUserDetails actor){management.updateStudent(id,req.toInput(),actor);return java.util.Map.of("updated",true);}
    @PatchMapping("/students/{id}/enabled") public Object setStudentEnabled(@PathVariable long id,@RequestBody EnabledBody req,@AuthenticationPrincipal PortalUserDetails actor){management.setStudentEnabled(id,req.enabled(),actor);return java.util.Map.of("enabled",req.enabled());}
    @PatchMapping("/students/{id}/group") public Object moveStudent(@PathVariable long id,@RequestBody MoveBody req,@AuthenticationPrincipal PortalUserDetails actor){management.moveStudent(id,req.groupId(),actor);return java.util.Map.of("moved",true);}
    @PostMapping("/teachers") @ResponseStatus(HttpStatus.CREATED) public Object createTeacher(@Valid @RequestBody TeacherBody req,@AuthenticationPrincipal PortalUserDetails actor){return management.createTeacher(req.toInput(),actor);}
    @PutMapping("/teachers/{id}") public Object updateTeacher(@PathVariable long id,@Valid @RequestBody TeacherBody req,@AuthenticationPrincipal PortalUserDetails actor){management.updateTeacher(id,req.toInput(),actor);return java.util.Map.of("updated",true);}
    @PatchMapping("/teachers/{id}/enabled") public Object setTeacherEnabled(@PathVariable long id,@RequestBody EnabledBody req,@AuthenticationPrincipal PortalUserDetails actor){management.setTeacherEnabled(id,req.enabled(),actor);return java.util.Map.of("enabled",req.enabled());}
    @PostMapping("/groups") @ResponseStatus(HttpStatus.CREATED) public Object createGroup(@Valid @RequestBody GroupBody req,@AuthenticationPrincipal PortalUserDetails actor){return java.util.Map.of("id",management.createGroup(req.toInput(),actor));}
    @PutMapping("/groups/{id}") public Object updateGroup(@PathVariable long id,@Valid @RequestBody GroupBody req,@AuthenticationPrincipal PortalUserDetails actor){management.updateGroup(id,req.toInput(),actor);return java.util.Map.of("updated",true);}
    @PutMapping("/courses/{id}") public Object updateCourse(@PathVariable long id,@Valid @RequestBody CourseBody req,@AuthenticationPrincipal PortalUserDetails actor){management.updateCourse(id,req.toInput(),actor);return java.util.Map.of("updated",true);}
    @DeleteMapping("/courses/{id}") public Object deactivateCourse(@PathVariable long id,@AuthenticationPrincipal PortalUserDetails actor){management.deactivateCourse(id,actor);return java.util.Map.of("active",false);}
    @GetMapping("/courses/{id}/students") public Object studentsByCourse(@PathVariable long id){return management.studentsByCourse(id);}

    public record StudentBody(@NotBlank @Size(max=160) String fullName,@NotBlank @Email @Size(max=160) String email,@Positive long groupId,@NotNull @DecimalMin("0") @Digits(integer=10,fraction=2) BigDecimal contractTotal,@NotNull @DecimalMin("0") @Digits(integer=10,fraction=2) BigDecimal contractPaid){AdminManagementService.StudentInput toInput(){if(contractPaid.compareTo(contractTotal)>0)throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST,"Оплата не может превышать стоимость контракта");return new AdminManagementService.StudentInput(fullName,email,groupId,contractTotal,contractPaid);}}
    public record TeacherBody(@NotBlank @Size(max=160) String fullName,@NotBlank @Email @Size(max=160) String email){AdminManagementService.TeacherInput toInput(){return new AdminManagementService.TeacherInput(fullName,email);}}
    public record GroupBody(@NotBlank @Size(max=60) String groupName,@NotBlank @Size(max=120) String programName,@Min(0) @Max(99) int admissionYear,@Min(0) @Max(99) int groupNumber,@Positive @Max(300) int requiredCredits){AdminManagementService.GroupInput toInput(){return new AdminManagementService.GroupInput(groupName,programName,admissionYear,groupNumber,requiredCredits);}}
    public record CourseBody(@NotBlank @Size(max=160) String title,@Positive long teacherId,@Positive @Max(60) int credits,@Positive @Max(500) int capacity,@Size(max=2000) String description){AdminManagementService.CourseInput toInput(){return new AdminManagementService.CourseInput(title,teacherId,credits,capacity,description);}}
    public record EnabledBody(boolean enabled){}
    public record MoveBody(@Positive long groupId){}
}
