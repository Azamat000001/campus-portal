package ru.campus.portal.controller;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.AuditService;
import ru.campus.portal.service.GradeWorkflowService;
import ru.campus.portal.service.PortalService;

class PortalControllerAccessTest {
    @Test void studentCannotReadAnotherStudentsProfile() {
        PortalController controller=new PortalController(null,null,null);
        PortalUserDetails student=new PortalUserDetails(1,"261201","x","STUDENT",7,"Student","SE-12",true);
        ResponseStatusException ex=assertThrows(ResponseStatusException.class,()->controller.student(8,student));
        assertEquals(403,ex.getStatusCode().value());
    }
    @Test void teacherCannotGradeCourseNotAssignedToThem() {
        PortalService service=new PortalService(null,null,null,null){@Override public boolean teacherOwnsCourse(long teacherId,long courseId){return false;}};PortalController controller=new PortalController(service,null,null);
        PortalUserDetails teacher=new PortalUserDetails(2,"teacher","x","TEACHER",3,"Teacher",null,true);
        ResponseStatusException ex=assertThrows(ResponseStatusException.class,()->controller.grade(new PortalController.GradeRequest(7,5,90.0,"Exam"),teacher));
        assertEquals(403,ex.getStatusCode().value());
    }
}
