package ru.campus.portal.controller;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import ru.campus.portal.model.PortalUserDetails;

import static org.assertj.core.api.Assertions.assertThat;

class SupportControllerTest {
    private final SupportController controller = new SupportController();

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
        assertThat(controller.chat(new SupportController.Question(topic + " privateText"), user).reply())
                .contains(expected).doesNotContain("private");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"privateText", "забыл пароль privateText", "оплата privateText"})
    void anonymousAnswerNeverEchoesInput(String message) {
        assertThat(controller.chat(new SupportController.Question(message), null).reply())
                .isNotBlank().doesNotContain("private");
    }
}
