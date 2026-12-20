package ru.campus.portal.service;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import ru.campus.portal.model.PortalUserDetails;

import static org.assertj.core.api.Assertions.assertThat;

class LocalFaqServiceTest {
    private final LocalFaqService faq = new LocalFaqService(null, null, null);

    @ParameterizedTest
    @CsvSource({
        "GPA и оценки, STUDENT, предварительный GPA",
        "курс по семестрам, STUDENT, секцию",
        "задание курса, STUDENT, срок",
        "работы студентов, TEACHER, проверить",
        "расписание ICS, STUDENT, Скачать ICS",
        "долг, STUDENT, Оплата контракта",
        "финансы, ADMIN, Финансовая сводка",
        "контракт, TEACHER, бухгалтерию",
        "восстановить учётную запись, STUDENT, одноразовой"
    })
    void answersWithoutDisclosingIdentity(String topic, String role, String expected) {
        var user = new PortalUserDetails(1, "privateLogin", "privateHash", role, 2, "privateName", "privateGroup", true);
        assertThat(faq.match(topic + " privateText", user))
                .contains(expected).doesNotContain("private");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"privateText", "забыл пароль privateText", "оплата privateText"})
    void anonymousAnswerNeverEchoesInput(String message) {
        assertThat(java.util.Objects.toString(faq.match(message, null), "Unknown question"))
                .isNotBlank().doesNotContain("private");
    }
}
