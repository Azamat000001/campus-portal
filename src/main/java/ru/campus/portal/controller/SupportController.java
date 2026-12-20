package ru.campus.portal.controller;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.CampusAssistantService;

@RestController
@RequestMapping("/api/support")
public class SupportController {
    private static final String CONTEXT = SupportController.class.getName() + ".conversation";
    private final CampusAssistantService assistant;

    public SupportController(CampusAssistantService assistant) { this.assistant = assistant; }

    @PostMapping("/chat")
    public CampusAssistantService.Reply chat(@Valid @RequestBody Question request,
                                             @AuthenticationPrincipal PortalUserDetails user,
                                             HttpSession session) {
        if (user == null || !user.enabled()) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN);
        return assistant.ask(request.message().strip(), request.allowExternal(), user, context(session));
    }

    @DeleteMapping("/chat")
    @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void clear(HttpSession session) {
        context(session).clear();
    }

    private CampusAssistantService.Conversation context(HttpSession session) {
        synchronized (session) {
            var value = (CampusAssistantService.Conversation) session.getAttribute(CONTEXT);
            if (value == null) {
                value = new CampusAssistantService.Conversation();
                session.setAttribute(CONTEXT, value);
            }
            return value;
        }
    }

    public record Question(@NotBlank @Size(max=CampusAssistantService.MAX_MESSAGE) String message, boolean allowExternal) {}
}
