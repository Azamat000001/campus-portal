package ru.campus.portal.service;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import ru.campus.portal.config.PortalMessages;
import ru.campus.portal.model.PortalUserDetails;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class LocalizationTest {
    @Test void bundlesHaveTheSameKeysAndRespectRequestedLocale() throws Exception {
        var base = bundle("messages.properties");
        assertThat(bundle("messages_en.properties").keySet()).isEqualTo(base.keySet());
        assertThat(bundle("messages_ky.properties").keySet()).isEqualTo(base.keySet());
        try {
            LocaleContextHolder.setLocale(Locale.forLanguageTag("ky-KG"));
            assertThat(PortalMessages.get("faq.balance")).isEqualTo("Келишим боюнча калдык:");
            LocaleContextHolder.setLocale(Locale.forLanguageTag("en-US"));
            assertThat(PortalMessages.get("faq.balance")).isEqualTo("Outstanding contract balance:");
            assertThat(PortalMessages.translate("Группа не найдена")).isEqualTo("Group not found");
        } finally { LocaleContextHolder.resetLocaleContext(); }
    }

    private Properties bundle(String name) throws Exception {
        var properties = new Properties();
        try (var reader = new InputStreamReader(getClass().getClassLoader().getResourceAsStream(name), StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties;
    }

    @Test void personalAcademicQuestionsNeverReachGeminiInAnyLanguage() {
        var portal = mock(PortalService.class);
        var schedules = mock(ScheduleService.class);
        var attendance = mock(AttendanceService.class);
        var gemini = mock(GeminiService.class);
        var user = new PortalUserDetails(1, "student", "hash", "STUDENT", 2, "Test Name", "Group 1", true);
        var faq = new LocalFaqService(portal, schedules, attendance);
        when(portal.grades(2)).thenReturn(List.of());
        when(schedules.week(any(), any(), isNull())).thenReturn(List.of());
        when(portal.student(2)).thenReturn(new ru.campus.portal.model.Student(2L, "Test Name", "Group 1", "test@example.invalid",
                new java.math.BigDecimal("20"), new java.math.BigDecimal("10"), "student", true));
        when(attendance.summary(2)).thenReturn(Map.of("overall", Map.of("total", 2, "rate", 50)));
        try {
            for (var sample : List.of(
                    List.of("ru-RU", "Мои оценки", "Моё расписание", "Мой долг", "Моя посещаемость"),
                    List.of("en-US", "My grades", "My schedule", "My balance", "My attendance"),
                    List.of("ky-KG", "Менин бааларым", "Менин жадыбалым", "Менин карызым", "Менин катышуум"))) {
                LocaleContextHolder.setLocale(Locale.forLanguageTag(sample.get(0)));
                var assistant = new CampusAssistantService(gemini, faq, 10);
                for (String question : sample.subList(1, 5))
                    assertThat(assistant.ask(question, true, user, new CampusAssistantService.Conversation()).source()).isEqualTo("local");
            }
            verify(gemini, never()).answer(anyList(), anyString());
        } finally { LocaleContextHolder.resetLocaleContext(); }
    }
}
