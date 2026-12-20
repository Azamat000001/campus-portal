package ru.campus.portal.controller;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import ru.campus.portal.service.CampusAssistantService;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SupportControllerTest {
    @Test void validatesInputBeforeCallingAssistant() throws Exception {
        var assistant = mock(CampusAssistantService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new SupportController(assistant)).build();
        for (String message : new String[]{"   ", "x".repeat(1201)}) {
            mvc.perform(post("/api/support/chat").contentType("application/json")
                    .content("{\"message\":\"" + message + "\"}")).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(assistant);
    }
}
