package ru.campus.portal.controller;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.campus.portal.exception.BusinessRuleException;
import ru.campus.portal.exception.ConflictException;
import ru.campus.portal.exception.ResourceNotFoundException;
import ru.campus.portal.exception.ValidationException;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AcademicExceptionContractTest {
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new Errors())
            .setControllerAdvice(new ApiExceptionHandler()).build();

    @Test void preservesErrorStatusesAndEnvelope() throws Exception {
        mvc.perform(get("/test/missing")).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").isString());
        mvc.perform(get("/test/invalid")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isString());
        mvc.perform(get("/test/conflict")).andExpect(status().isConflict()).andExpect(jsonPath("$.message").isString());
        mvc.perform(get("/test/rule")).andExpect(status().isConflict()).andExpect(jsonPath("$.message").isString());
    }

    @RestController
    static class Errors {
        @GetMapping("/test/missing") void missing() { throw new ResourceNotFoundException(); }
        @GetMapping("/test/invalid") void invalid() { throw new ValidationException(); }
        @GetMapping("/test/conflict") void conflict() { throw new ConflictException(); }
        @GetMapping("/test/rule") void rule() { throw new BusinessRuleException(null); }
    }
}
