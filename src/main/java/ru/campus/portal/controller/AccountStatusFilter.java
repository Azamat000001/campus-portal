package ru.campus.portal.controller;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.filter.OncePerRequestFilter;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.AccountService;

final class AccountStatusFilter extends OncePerRequestFilter {
    private final AccountService accounts;

    AccountStatusFilter(AccountService accounts) { this.accounts = accounts; }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof PortalUserDetails user && !isCurrent(user)) {
            SecurityContextHolder.clearContext();
            var session = request.getSession(false);
            if (session != null) session.invalidate();
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"message\":\"Войдите в систему заново\"}");
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean isCurrent(PortalUserDetails user) {
        try {
            var current = accounts.loadUserByUsername(user.username());
            return current.enabled() && current.equals(user);
        } catch (UsernameNotFoundException absent) {
            return false;
        }
    }
}
