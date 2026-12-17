package ru.campus.portal.controller;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.AssignmentService;
import ru.campus.portal.service.GradeWorkflowService;
import ru.campus.portal.service.PortalService;

import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GradeValidationTest {
    private final AssignmentService assignments = mock(AssignmentService.class);
    private final GradeWorkflowService grades = mock(GradeWorkflowService.class);
    private final PortalService portal = mock(PortalService.class);
    private final PortalUserDetails teacher = new PortalUserDetails(2,"teacher","x","TEACHER",3,"Teacher",null,true);
    private MockMvc mvc;

    @BeforeEach void setup() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(teacher, null, "ROLE_TEACHER"));
        mvc = MockMvcBuilders.standaloneSetup(new AssignmentController(assignments, new org.springframework.mock.env.MockEnvironment()), new PortalController(portal, grades, null))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new ApiExceptionHandler()).build();
    }

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    private void submitBoth(String field, int expectedPost, int expectedPut) throws Exception {
        mvc.perform(post("/api/grades").contentType(APPLICATION_JSON)
                .content("{" + field + "\"studentId\":7,\"courseId\":5,\"assessment\":\"Exam\"}"))
                .andExpect(status().is(expectedPost));
        mvc.perform(put("/api/assignments/submissions/9/grade").contentType(APPLICATION_JSON)
                .content("{" + field + "\"comment\":\"OK\"}"))
                .andExpect(status().is(expectedPut));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "\"score\":null,", "\"score\":-0.1,", "\"score\":100.1,"})
    void rejectsInvalidScoreBeforeService(String field) throws Exception {
        submitBoth(field, 400, 400);
        verifyNoInteractions(assignments, grades, portal);
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, 83.5, 100})
    void acceptsExplicitScore(double score) throws Exception {
        when(portal.teacherOwnsCourse(3,5)).thenReturn(true);
        when(portal.studentEnrolled(7,5)).thenReturn(true);
        submitBoth("\"score\":" + score + ",", 201, 200);
        verify(grades).set(7,5,score,"Exam",teacher);
        verify(assignments).gradeSubmission(9,score,"OK",teacher);
    }
}
