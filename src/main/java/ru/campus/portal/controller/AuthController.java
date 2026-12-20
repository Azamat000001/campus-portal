package ru.campus.portal.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.config.PortalMessages;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final LoginLimiter limiter = new LoginLimiter();
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository contexts;
    public AuthController(AuthenticationManager authenticationManager, SecurityContextRepository contexts) {
        this.authenticationManager = authenticationManager; this.contexts = contexts;
    }

    @GetMapping("/csrf")
    public CsrfToken csrf(CsrfToken token) { return token; }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest request, HttpServletRequest httpRequest, HttpServletResponse response) {
        if (request.username() == null || request.password() == null) return ResponseEntity.badRequest().body(new Message(PortalMessages.translate("Введите логин и пароль")));
        if (request.username().length() > 80 || request.username().isBlank() || request.password().isEmpty())
            return ResponseEntity.badRequest().body(new Message(PortalMessages.translate("Введите логин и пароль")));
        if (!limiter.allow(httpRequest.getRemoteAddr(), request.username())) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).header("Retry-After", "60")
                    .body(new Message(PortalMessages.translate("Слишком много попыток. Повторите через минуту.")));
        }
        try {
            Authentication authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(request.username().trim(), request.password()));
            if (httpRequest.getSession(false) != null) httpRequest.changeSessionId();
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            contexts.saveContext(context, httpRequest, response);
            return ResponseEntity.ok(identity((PortalUserDetails) authentication.getPrincipal()));
        } catch (AuthenticationException ex) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new Message(PortalMessages.translate("Неверный логин/пароль или аккаунт заблокирован")));
        }
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(@AuthenticationPrincipal PortalUserDetails user) {
        return user == null ? ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new Message(PortalMessages.translate("Войдите в систему"))) : ResponseEntity.ok(identity(user));
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(HttpServletRequest request, HttpServletResponse response) {
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
        contexts.saveContext(SecurityContextHolder.createEmptyContext(), request, response);
        return ResponseEntity.noContent().build();
    }

    private Identity identity(PortalUserDetails u) {
        return new Identity(u.username(), u.fullName(), u.role(), u.personId(), u.groupName());
    }
    public record LoginRequest(String username, String password) {}
    public record Identity(String username, String fullName, String role, long personId, String groupName) {}
    public record Message(String message) {}
}
