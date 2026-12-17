package ru.campus.portal.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.PortalService;

@RestController
@RequestMapping("/api/teacher")
public class TeacherController {
    private final PortalService portal;
    public TeacherController(PortalService portal){this.portal=portal;}
    @GetMapping("/courses/{courseId}/students")
    public Object students(@PathVariable long courseId,@AuthenticationPrincipal PortalUserDetails user){
        if(!"TEACHER".equals(user.role()))throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if(!portal.teacherOwnsCourse(user.personId(),courseId))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Курс не назначен вам");
        return portal.studentsForCourse(courseId,user.personId());
    }
}
