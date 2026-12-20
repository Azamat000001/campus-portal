package ru.campus.portal.service;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import ru.campus.portal.model.PortalUserDetails;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class CampusAssistantServiceTest {
    private final GeminiService gemini = mock(GeminiService.class);
    private final LocalFaqService local = mock(LocalFaqService.class);
    private final PortalUserDetails user = new PortalUserDetails(1, "alice", "hash", "STUDENT", 2, "Alice Example", "Class 4", true);
    private final CampusAssistantService.Conversation context = new CampusAssistantService.Conversation();

    @Test void sendsOnlyConsentBasedGeneralTurnsAndClearsContext() {
        var assistant = new CampusAssistantService(gemini, local, 20);
        when(gemini.available()).thenReturn(true);
        when(gemini.answer(anyList(), anyString())).thenReturn(new GeminiService.Result(GeminiService.Status.ANSWER,"Answer"));
        when(local.match("my grades", user)).thenReturn("Local grade only");
        assertThat(assistant.ask("my grades", true, user, context).source()).isEqualTo("local");
        assertThat(assistant.ask("Explain loops", false, user, context).source()).isEqualTo("fallback");
        assertThat(assistant.ask("Explain arrays for Alice Example", true, user, context).source()).isEqualTo("fallback");
        assertThat(assistant.ask("Explain loops", true, user, context).source()).isEqualTo("gemini");
        assistant.ask("Give an example", true, user, context);
        verify(gemini).answer(List.of(new GeminiService.Turn("user","Explain loops"), new GeminiService.Turn("model","Answer")), "Give an example");
        context.clear();
        assistant.ask("Explain functions", true, user, context);
        verify(gemini).answer(List.of(), "Explain functions");
    }

    @Test void fallbackAndSafetyAreDistinctAndBudgetIsEnforced() {
        var assistant = new CampusAssistantService(gemini, local, 2);
        when(gemini.available()).thenReturn(true);
        when(gemini.answer(anyList(), anyString())).thenReturn(
                new GeminiService.Result(GeminiService.Status.BLOCKED,null),
                new GeminiService.Result(GeminiService.Status.UNAVAILABLE,null));
        assertThat(assistant.ask("Explain loops", true, user, context).source()).isEqualTo("blocked");
        assertThat(assistant.ask("Explain loops", true, user, context).source()).isEqualTo("fallback");
        assertThat(assistant.ask("Explain loops", true, user, context).source()).isEqualTo("fallback");
        verify(gemini,times(2)).answer(anyList(),anyString());
    }

    @Test void limitsEachAccountAndDoesNotCallWithMissingKey() {
        assertThat(new GeminiService(true, "", "gemini-3.5-flash-lite").available()).isFalse();
        var assistant = new CampusAssistantService(gemini, local, 5);
        for (int i=0;i<6;i++) assertThat(assistant.ask("Explain loops",true,user,context).source()).isEqualTo("fallback");
        assertThat(assistant.ask("Explain loops",true,user,context).source()).isEqualTo("limit");
        verify(gemini, never()).answer(anyList(),anyString());
    }

    @Test void routesGeneralAcademicKeywordsToGeminiAndKeepsPortalRequestsLocal() {
        var faq = new LocalFaqService(mock(PortalService.class), mock(ScheduleService.class), mock(AttendanceService.class));
        var assistant = new CampusAssistantService(gemini, faq, 10);
        when(gemini.available()).thenReturn(true);
        when(gemini.answer(anyList(), anyString())).thenReturn(new GeminiService.Result(GeminiService.Status.ANSWER, "Answer"));
        assertThat(assistant.ask("Explain GPA", true, user, context).source()).isEqualTo("gemini");
        assertThat(assistant.ask("Explain recursion with an example", true, user, context).source()).isEqualTo("gemini");
        assertThat(assistant.ask("How do I view grades in the portal?", true, user, context).source()).isEqualTo("local");
        assertThat(assistant.ask("Explain recursion", false, user, context).reason()).isEqualTo(GeminiService.Reason.NO_CONSENT);
        verify(gemini, times(2)).answer(anyList(), anyString());
    }

    @Test void reportsDisabledAndMissingKeyWithoutCallingProvider() {
        var disabled = new GeminiService(false, "", "gemini-3.5-flash-lite");
        var missing = new GeminiService(true, "", "gemini-3.5-flash-lite");
        assertThat(disabled.configurationReason()).isEqualTo(GeminiService.Reason.DISABLED);
        assertThat(missing.configurationReason()).isEqualTo(GeminiService.Reason.MISSING_KEY);
        var assistant = new CampusAssistantService(missing, local, 10);
        assertThat(assistant.ask("Explain recursion", true, user, context).reason()).isEqualTo(GeminiService.Reason.MISSING_KEY);
    }

    @Test void localDebtUsesOnlyAuthenticatedStudentId() {
        var portal = mock(PortalService.class);
        when(portal.student(user.personId())).thenReturn(new ru.campus.portal.model.Student(user.personId(), "Private", "Group",
                "private@example.invalid", new java.math.BigDecimal("25.00"), new java.math.BigDecimal("10.00"), "login", true));
        var faq = new LocalFaqService(portal, mock(ScheduleService.class), mock(AttendanceService.class));
        assertThat(faq.match("What is my balance?",user)).contains("15.00").doesNotContain("Private");
        verify(portal).student(user.personId());
    }

    @Test void refusesSecondRequestWhileTheConversationIsGenerating() throws Exception {
        var assistant = new CampusAssistantService(gemini, local, 10);
        var entered = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        when(gemini.available()).thenReturn(true);
        when(gemini.answer(anyList(), anyString())).thenAnswer(invocation -> {
            entered.countDown();
            if (!release.await(3, java.util.concurrent.TimeUnit.SECONDS)) throw new AssertionError("test timed out");
            return new GeminiService.Result(GeminiService.Status.ANSWER, "Answer");
        });
        var executor = java.util.concurrent.Executors.newSingleThreadExecutor();
        try {
            var first = executor.submit(() -> assistant.ask("Explain loops",true,user,context));
            assertThat(entered.await(3,java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            assertThat(assistant.ask("Another example",true,user,context).source()).isEqualTo("limit");
            release.countDown();
            assertThat(first.get(3,java.util.concurrent.TimeUnit.SECONDS).source()).isEqualTo("gemini");
            verify(gemini,times(1)).answer(anyList(),anyString());
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }
}
