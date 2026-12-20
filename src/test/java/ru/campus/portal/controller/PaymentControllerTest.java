package ru.campus.portal.controller;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.PaymentService;

class PaymentControllerTest {
    private final PaymentService service = mock(PaymentService.class);
    private final PortalUserDetails admin = new PortalUserDetails(1, "test", "unused", "ADMIN", 0, "Test", null, true);
    private MockMvc mvc;

    @BeforeEach void setup() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(admin, null, admin.getAuthorities()));
        mvc = MockMvcBuilders.standaloneSetup(new PaymentController(service))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .setControllerAdvice(new ApiExceptionHandler()).build();
    }

    @AfterEach void clearContext() { SecurityContextHolder.clearContext(); }

    @Test void returnsHistoryWithExistingShape() throws Exception {
        when(service.history(7, admin)).thenReturn(List.of(Map.of("total", 100, "paid", 25)));
        mvc.perform(get("/api/students/7/payments"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].total").value(100))
                .andExpect(jsonPath("$[0].paid").value(25));
    }

    @Test void createsPaymentAndValidatesRequest() throws Exception {
        when(service.recordPayment(7, "receipt", LocalDate.of(2020, 1, 1), new BigDecimal("25.50"), admin))
                .thenReturn(Map.of("id", 42L));
        mvc.perform(post("/api/students/7/payments").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"receipt":"receipt","paidOn":"2020-01-01","amount":25.50}
                                """))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(42));
        mvc.perform(post("/api/students/7/payments").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"receipt":"","paidOn":"2020-01-01","amount":-1}
                                """))
                .andExpect(status().isBadRequest());
        verify(service, times(1)).recordPayment(eq(7L), anyString(), any(), any(), eq(admin));
    }
}
