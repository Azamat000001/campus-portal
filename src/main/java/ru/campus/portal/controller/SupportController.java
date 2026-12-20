package ru.campus.portal.controller;

import java.util.Locale;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.campus.portal.model.PortalUserDetails;

@RestController
@RequestMapping("/api/support")
public class SupportController {
    @PostMapping("/chat")
    public Reply chat(@RequestBody Question request, @AuthenticationPrincipal PortalUserDetails user) {
        String q = request.message() == null ? "" : request.message().toLowerCase(Locale.ROOT).replace('ё', 'е');
        String role = user == null ? "" : user.role();
        if (q.contains("парол") || q.contains("восстанов") || q.contains("сброс") || q.contains("войти"))
            return new Reply("Для восстановления доступа обратитесь к администратору за одноразовой ссылкой. Не отправляйте в чат пароль или ссылку.");
        if (q.contains("ics") || q.contains("календар") || q.contains("экспорт распис"))
            return new Reply("В разделе «Расписание» выберите неделю и нажмите «Скачать ICS». Импортируйте файл в личный календарь. После переноса занятий обновите события вручную.");
        if (q.contains("gpa") || q.contains("кредит") || q.contains("средний балл"))
            return new Reply("В разделе «Обзор» студента показаны предварительный GPA по шкале до 4,00 и зачтённые кредиты. Проверьте результаты в разделе «Оценки».");
        if (q.contains("задани") || q.contains("работ") || q.contains("дедлайн") || q.contains("домаш"))
            return new Reply("TEACHER".equals(role)
                    ? "В разделе «Задания» выберите задание своего курса, чтобы проверить сданные работы."
                    : "Откройте «Задания», проверьте срок и условия сдачи. Если загрузка файлов отключена, уточните способ сдачи у преподавателя.");
        if (q.contains("оплат") || q.contains("контракт") || q.contains("долг") || q.contains("финанс"))
            return new Reply(switch (role) {
                case "ADMIN" -> "Откройте раздел «Финансовая сводка» для просмотра начислений и оплат.";
                case "STUDENT" -> "Начисления, платежи и остаток доступны в разделе «Оплата контракта».";
                default -> "Сведения об оплате доступны студенту в личном кабинете. По вопросам расчётов обратитесь в бухгалтерию.";
            });
        if (q.contains("распис") || q.contains("заняти") || q.contains("урок"))
            return new Reply("В разделе «Расписание» выберите неделю и проверьте дату, время и аудиторию занятия.");
        if (q.contains("оцен") || q.contains("балл") || q.contains("успева"))
            return new Reply("Студент может проверить результаты в разделе «Оценки». По поводу исправлений обратитесь к преподавателю курса.");
        if (q.contains("курс") || q.contains("запис") || q.contains("семестр") || q.contains("секци"))
            return new Reply("В разделе «Курсы по семестрам» проверьте семестр, группу и секцию. Для записи студента требуется свободное место в выбранной секции.");
        return new Reply("Я локальный Campus-помощник. Подскажу, где найти расписание, ICS, оценки, GPA, курсы, задания, оплату и помощь с паролем. Не присылайте личные данные.");
    }

    public record Question(String message) {}
    public record Reply(String reply) {}
}
