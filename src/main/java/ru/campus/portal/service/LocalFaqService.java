package ru.campus.portal.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;
import org.springframework.stereotype.Service;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class LocalFaqService {
    private final PortalService portal;
    private final ScheduleService schedules;
    private final AttendanceService attendance;

    public LocalFaqService(PortalService portal, ScheduleService schedules, AttendanceService attendance) {
        this.portal = portal;
        this.schedules = schedules;
        this.attendance = attendance;
    }

    static boolean english(String message) {
        return message != null && !message.matches("(?s).*\\p{IsCyrillic}.*");
    }

    public String match(String message, PortalUserDetails user) {
        String normalized = message == null ? "" : message.toLowerCase(Locale.ROOT).replace('ё','е');
        boolean en = english(message);
        boolean student = user != null && user.enabled() && "STUDENT".equals(user.role());
        boolean teacher = user != null && user.enabled() && "TEACHER".equals(user.role());
        boolean own = normalized.matches("(?s).*(\\b(my|mine)\\b|\\b(мой|моя|мое|мои)\\b|у меня|мне поставили|я должен|я пропустил).*");
        if (own && normalized.matches("(?s).*(schedule|timetable|расписан).*")) {
            if (!student && !teacher) return signIn(en);
            var items = schedules.week(user, LocalDate.now(ZoneId.of("Asia/Bishkek")), null)
                    .stream().filter(item -> !"CANCELLED".equals(item.status())).limit(5).toList();
            if (items.isEmpty()) return en ? "No classes found this week." : "На этой неделе занятий не найдено.";
            return (en ? "This week:\n" : "На этой неделе:\n") + items.stream()
                    .map(x -> x.date() + " · " + x.startsAt() + " · " + x.course() + " · " + x.room())
                    .collect(java.util.stream.Collectors.joining("\n"));
        }
        if (own && normalized.matches("(?s).*(grades?|marks|оценк|балл).*")) {
            if (!student) return signIn(en);
            var grades = portal.grades(user.personId()).stream().limit(5).toList();
            if (grades.isEmpty()) return en ? "No legacy grades found. See Semester Courses for your term grades."
                    : "В прежнем журнале оценок нет. Семестровые оценки доступны в разделе «Курсы по семестрам».";
            return (en ? "Legacy grades (semester grades are in Semester Courses):\n"
                    : "Последние оценки из прежнего журнала. Семестровые оценки — в разделе «Курсы по семестрам».\n")
                    + grades.stream().map(g -> g.course() + " · " + g.assessment() + " · " + g.score())
                    .collect(java.util.stream.Collectors.joining("\n"));
        }
        if (own && normalized.matches("(?s).*(debt|balance|tuition|задолжен|оплат|долг|контракт|должен).*")) {
            if (!student) return signIn(en);
            var profile = portal.student(user.personId());
            return (en ? "Outstanding contract balance: " : "Остаток по контракту: ")
                    + profile.contractTotal().subtract(profile.contractPaid()).toPlainString() + " KGS";
        }
        if (normalized.matches("(?s).*(attendance|посещаем|пропуск|пропустил).*")) {
            if (own && !student) return signIn(en);
            if (own) {
                var summary = (java.util.Map<?, ?>) attendance.summary(user.personId()).get("overall");
                return (en ? "Attendance · " : "Посещаемость · ") + summary.get("total")
                        + (en ? " marked sessions" : " отмеченных занятий")
                        + (summary.get("rate") == null ? "" : " · " + summary.get("rate") + "%");
            }
            return en ? "Open Attendance in the portal." : "Откройте раздел «Посещаемость».";
        }
        if (en && normalized.matches("(?s).*(password|sign in|reset link).*")) return "Ask your administrator for a one-time recovery link. Never share passwords or recovery links in chat.";
        if (en && normalized.matches("(?s).*(ics|portal|tuition|campus|gradebook|my course|grades|schedule|balance).*")) return "Use Schedule for classes and ICS export, Semester Courses for term grades, and Contract Payments for your balance.";
        String q = message == null ? "" : message.toLowerCase(Locale.ROOT).replace('ё', 'е');
        String role = user == null ? "" : user.role();
        if (q.contains("парол") || q.contains("восстанов") || q.contains("сброс") || q.contains("войти"))
            return ("Для восстановления доступа обратитесь к администратору за одноразовой ссылкой. Не отправляйте в чат пароль или ссылку.");
        if (q.contains("ics") || q.contains("календарь занятий") || q.contains("экспорт распис"))
            return ("В разделе «Расписание» выберите неделю и нажмите «Скачать ICS». Импортируйте файл в личный календарь. После переноса занятий обновите события вручную.");
        if (q.contains("gpa") || q.contains("кредит") || q.contains("средний балл"))
            return ("В разделе «Обзор» студента показаны предварительный GPA по шкале до 4,00 и зачтённые кредиты. Проверьте результаты в разделе «Оценки».");
        if (q.contains("задани") || q.contains("работы студентов") || q.contains("дедлайн") || q.contains("домаш"))
            return ("TEACHER".equals(role)
                    ? "В разделе «Задания» выберите задание своего курса, чтобы проверить сданные работы."
                    : "Откройте «Задания», проверьте срок и условия сдачи. Если загрузка файлов отключена, уточните способ сдачи у преподавателя.");
        if (q.contains("оплат") || q.contains("контракт") || q.contains("долг") || q.contains("финанс"))
            return (switch (role) {
                case "ADMIN" -> "Откройте раздел «Финансовая сводка» для просмотра начислений и оплат.";
                case "STUDENT" -> "Начисления, платежи и остаток доступны в разделе «Оплата контракта».";
                default -> "Сведения об оплате доступны студенту в личном кабинете. По вопросам расчётов обратитесь в бухгалтерию.";
            });
        if (q.contains("распис") || q.contains("мое занятие"))
            return ("В разделе «Расписание» выберите неделю и проверьте дату, время и аудиторию занятия.");
        if (q.contains("оцен") || q.contains("балл") || q.contains("успева"))
            return ("Студент может проверить результаты в разделе «Оценки». По поводу исправлений обратитесь к преподавателю курса.");
        if (q.contains("курс") || q.contains("запись на курс") || q.contains("семестр") || q.contains("секци"))
            return ("В разделе «Курсы по семестрам» проверьте семестр, группу и секцию. Для записи студента требуется свободное место в выбранной секции.");
        return null;
    }

    private static String signIn(boolean en) {
        return en ? "This is available only to the authorized account in the portal."
                : "Эти сведения доступны только авторизованному владельцу в портале.";
    }
}
