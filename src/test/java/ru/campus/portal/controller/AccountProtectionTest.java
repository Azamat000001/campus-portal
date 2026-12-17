package ru.campus.portal.controller;

import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.AccountService;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AccountProtectionTest {
    @Test void limitsLoginAcrossAddressesAndExpires() {
        Clock clock = mock(Clock.class);
        var limiter = new LoginLimiter(clock);
        for (int i = 0; i < 5; i++) assertTrue(limiter.allow("ip" + i, "user"));
        assertFalse(limiter.allow("other", " USER "));
        when(clock.millis()).thenReturn(60_000L);
        assertTrue(limiter.allow("other", "user"));
    }

    @Test void limitsAddressAcrossLogins() {
        var limiter = new LoginLimiter();
        for (int i = 0; i < 30; i++) assertTrue(limiter.allow("source", "user" + i));
        assertFalse(limiter.allow("source", "other"));
    }

    @Test void disablingAccountRejectsBothSessionsEvenAfterReactivation() throws Exception {
        var accounts = mock(AccountService.class);
        var filter = new AccountStatusFilter(accounts);
        var active = user(true);
        var reactivated = new PortalUserDetails(1, "alice", "hash", "STUDENT", 2, "Alice", "A", true, 1);
        when(accounts.loadUserByUsername("alice")).thenReturn(user(false), reactivated);
        try {
            for (int i = 0; i < 2; i++) {
                SecurityContextHolder.getContext().setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(active, null, active.getAuthorities()));
                var request = new MockHttpServletRequest();
                var session = (MockHttpSession) request.getSession();
                var response = new MockHttpServletResponse();
                var chain = new MockFilterChain();
                filter.doFilter(request, response, chain);
                assertEquals(401, response.getStatus());
                assertTrue(session.isInvalid());
                assertNull(chain.getRequest());
                assertNull(SecurityContextHolder.getContext().getAuthentication());
            }
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private PortalUserDetails user(boolean enabled) {
        return new PortalUserDetails(1, "alice", "hash", "STUDENT", 2, "Alice", "A", enabled);
    }
}
