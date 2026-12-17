package ru.campus.portal.controller;

import java.util.Locale;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.PortalService;

@RestController
@RequestMapping("/api/support")
public class SupportController {
    private final PortalService portal;
    public SupportController(PortalService portal) { this.portal = portal; }

    @PostMapping("/chat")
    public Reply chat(@RequestBody Question request, @AuthenticationPrincipal PortalUserDetails user) {
        String q = request.message() == null ? "" : request.message().toLowerCase(Locale.ROOT);
        if (user == null) return new Reply("Привет! Я Campus-помощник. Войди в систему, чтобы я мог подсказать твои личные данные. Пока могу рассказать, где находятся расписание, оценки, курсы и оплата.");
        if (q.contains("распис") || q.contains("заняти") || q.contains("урок")) {
            if (!"STUDENT".equals(user.role())) return new Reply("Расписание студентов доступно в разделе «Расписание». Сейчас личное расписание преподавателя не настроено.");
            var items = portal.schedule(user.personId());
            if (items.isEmpty()) return new Reply("В расписании пока нет занятий. Запишись на курс в разделе «Курсы».");
            return new Reply("Твои ближайшие занятия: " + items.stream().limit(4).map(x -> day(x.dayOfWeek()) + " в " + x.startsAt().toString().substring(0,5) + " — " + x.course() + " (" + x.room() + ")").reduce((a,b) -> a + "; " + b).orElse("занятий нет") + ".");
        }
        if (q.contains("оцен") || q.contains("балл") || q.contains("успева")) {
            if (!"STUDENT".equals(user.role())) return new Reply("Оценки студентов можно посмотреть в разделе «Оценки».");
            var grades = portal.grades(user.personId());
            if (grades.isEmpty()) return new Reply("Оценок пока нет. Когда преподаватель выставит результат, он появится в разделе «Оценки».");
            return new Reply("Последние оценки: " + grades.stream().limit(4).map(x -> x.course() + " — " + x.score() + "/100 (" + x.assessment() + ")").reduce((a,b) -> a + "; " + b).orElse("") + ".");
        }
        if (q.contains("оплат") || q.contains("контракт") || q.contains("долг")) {
            if (!"STUDENT".equals(user.role())) return new Reply("Сводка по оплатам находится в разделе «Администрирование».");
            var s = portal.student(user.personId());
            return new Reply("По контракту оплачено " + s.contractPaid() + " сом из " + s.contractTotal() + " сом. Остаток: " + s.getDebt() + " сом. Подробности — в разделе «Оплата контракта».");
        }
        if (q.contains("курс") || q.contains("запис")) return new Reply("Открой раздел «Курсы»: там можно посмотреть доступные дисциплины и записаться, если есть свободные места.");
        if (q.contains("привет") || q.contains("помощ") || q.contains("умеешь") || q.contains("что ты")) return new Reply("Я Campus-помощник. Спроси меня про расписание, оценки, оплату или запись на курсы. Я отвечаю по данным портала.");
        return new Reply("Пока я умею подсказывать по расписанию, оценкам, оплате и курсам. Попробуй спросить, например: «Какие у меня оценки?»");
    }
    private String day(int n) { return switch (n) { case 1 -> "Понедельник"; case 2 -> "Вторник"; case 3 -> "Среда"; case 4 -> "Четверг"; case 5 -> "Пятница"; case 6 -> "Суббота"; case 7 -> "Воскресенье"; default -> "День"; }; }
    public record Question(String message) {}
    public record Reply(String reply) {}
}
