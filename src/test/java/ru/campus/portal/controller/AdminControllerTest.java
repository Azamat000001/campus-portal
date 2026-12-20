package ru.campus.portal.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import ru.campus.portal.service.AdminQueryService;

class AdminControllerTest {
    private final AdminQueryService queries = mock(AdminQueryService.class);
    private final AdminController controller = new AdminController(queries, null, null, null);

    @Test void financePreservesResponseShape() throws Exception {
        when(queries.finance()).thenReturn(Map.of("totals", Map.of("paidTotal", 25),
                "debtors", List.of(Map.of("id", 7, "debt", 75))));
        MockMvcBuilders.standaloneSetup(controller).build().perform(get("/api/admin/finance"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totals.paidTotal").value(25))
                .andExpect(jsonPath("$.debtors[0].debt").value(75));
    }

    @Test void groupsPreserveResponseShape() throws Exception {
        when(queries.groups()).thenReturn(List.of(Map.of("id", 1, "groupName", "G")));
        MockMvcBuilders.standaloneSetup(controller).build().perform(get("/api/admin/groups"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].groupName").value("G"));
    }
}
