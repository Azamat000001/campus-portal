package ru.campus.portal.controller;

import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.model.Student;
import ru.campus.portal.service.PortalService;
import ru.campus.portal.service.AuditService;
import ru.campus.portal.service.GradeWorkflowService;

@RestController
@RequestMapping("/api")
public class PortalController {
    private final PortalService service;
    private final GradeWorkflowService gradeWorkflow;private final AuditService audit;
    public PortalController(PortalService service,GradeWorkflowService gradeWorkflow,AuditService audit) { this.service = service;this.gradeWorkflow=gradeWorkflow;this.audit=audit; }

    @GetMapping("/students") public Object students(@AuthenticationPrincipal PortalUserDetails user) { if(!"ADMIN".equals(user.role()))throw new ResponseStatusException(HttpStatus.FORBIDDEN);return service.students(); }
    @GetMapping("/students/{id}") public Student student(@PathVariable long id, @AuthenticationPrincipal PortalUserDetails user) { ownOrStaff(user, id); return service.student(id); }
    @GetMapping("/students/{id}/courses") public Object studentCourses(@PathVariable long id, @AuthenticationPrincipal PortalUserDetails user) { ownOrStaff(user, id); return service.coursesForStudent(id); }
    @GetMapping("/students/{id}/schedule") public Object schedule(@PathVariable long id, @AuthenticationPrincipal PortalUserDetails user) { ownOrStaff(user, id); return service.schedule(id); }
    @GetMapping("/students/{id}/grades") public Object grades(@PathVariable long id, @AuthenticationPrincipal PortalUserDetails user) { ownOrStaff(user, id); return service.grades(id); }
    @GetMapping("/courses") public Object courses() { return service.courses(); }
    @PostMapping("/students/{studentId}/courses/{courseId}") @ResponseStatus(HttpStatus.CREATED)
    public void enroll(@PathVariable long studentId, @PathVariable long courseId, @AuthenticationPrincipal PortalUserDetails user) {
        if (!"ADMIN".equals(user.role()) && (!"STUDENT".equals(user.role()) || user.personId() != studentId)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        service.enroll(studentId, courseId);
    }
    @GetMapping("/teachers") public Object teachers(@AuthenticationPrincipal PortalUserDetails user) { if(!"ADMIN".equals(user.role()))throw new ResponseStatusException(HttpStatus.FORBIDDEN);return service.teachers(); }
    @GetMapping("/grades") public Object allGrades(@AuthenticationPrincipal PortalUserDetails user) { return "TEACHER".equals(user.role())?service.gradesForTeacher(user.personId()):service.allGrades(); }
    @PostMapping("/grades") @ResponseStatus(HttpStatus.CREATED)
    public void grade(@Valid @RequestBody GradeRequest req, @AuthenticationPrincipal PortalUserDetails user) {
        if (req.score() < 0 || req.score() > 100 || req.assessment() == null || req.assessment().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Проверьте оценку и название работы");
        if ("TEACHER".equals(user.role()) && !service.teacherOwnsCourse(user.personId(), req.courseId())) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Этот курс не назначен вам");
        if(!service.studentEnrolled(req.studentId(),req.courseId()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Студент не записан на курс");
        gradeWorkflow.set(req.studentId(), req.courseId(), req.score(), req.assessment().trim(),user);
    }
    @PostMapping("/courses") @ResponseStatus(HttpStatus.CREATED) public Map<String,Long> addCourse(@Valid @RequestBody CourseRequest req,@AuthenticationPrincipal PortalUserDetails user) {Long id=service.addCourse(req.title().trim(),req.teacherId(),req.credits(),req.capacity(),req.description()==null?"":req.description().trim());audit.record(user,"COURSE_CREATED","COURSE",id,null,req);return Map.of("id",id);}
    @GetMapping("/admin/summary") public Object summary() { return service.dashboard(); }

    private void ownOrStaff(PortalUserDetails user, long id) {
        if (!("ADMIN".equals(user.role())||("STUDENT".equals(user.role())&&user.personId()==id))) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    @ExceptionHandler(IllegalArgumentException.class) @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String,String> badRequest(IllegalArgumentException ex) { return Map.of("message", ex.getMessage()); }
    public record GradeRequest(@Positive long studentId,@Positive long courseId,@NotNull @DecimalMin("0.0") @DecimalMax("100.0") Double score,@NotBlank @Size(max=120) String assessment) {}
    public record CourseRequest(@NotBlank @Size(max=160) String title,@Positive long teacherId,@Positive @Max(60) int credits,@Positive @Max(500) int capacity,@Size(max=2000) String description) {}
}
