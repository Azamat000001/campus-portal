package ru.campus.portal.service;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;
import org.springframework.stereotype.Service;
import ru.campus.portal.config.PortalMessages;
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

    private static boolean has(String text, String regex) { return text.matches("(?s).*(" + regex + ").*"); }
    private static String msg(String key) { return PortalMessages.get("faq." + key); }

    public String match(String message, PortalUserDetails user) {
        String q = message == null ? "" : message.toLowerCase(Locale.ROOT).replace('ё','е');
        boolean student = user != null && user.enabled() && "STUDENT".equals(user.role());
        boolean teacher = user != null && user.enabled() && "TEACHER".equals(user.role());
        boolean own = has(q, "\\b(my|mine)\\b|мой|моя|мое|мои|моих|свои|свою|своих|мою|моих|мне|мной|did i|do i have|for me|у меня|я должен|я пропустил|менин|менде|мага|бааларым|жадыбалым|карызым|төлөмүм|катышуум|сабактарым");
        boolean schedule = has(q, "schedule|timetable|расписан|жадыбал");
        boolean grades = has(q, "grades?|marks|оценк|балл|баа|баалар");
        boolean finance = has(q, "debt|balance|tuition|задолжен|оплат|долг|контракт|должен|карыз|төлөм|келишим");
        boolean attendanceTopic = has(q, "attendance|посещаем|пропуск|пропустил|катыш");
        if (own && schedule) {
            if (!student && !teacher) return msg("signIn");
            var items = schedules.week(user, LocalDate.now(ZoneId.of("Asia/Bishkek")), null)
                    .stream().filter(item -> !"CANCELLED".equals(item.status())).limit(5).toList();
            if (items.isEmpty()) return msg("noClasses");
            var date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(PortalMessages.locale());
            var time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(PortalMessages.locale());
            return msg("week") + "\n" + items.stream()
                    .map(item -> date.format(item.date()) + " · " + time.format(item.startsAt()) + " · " + item.course() + " · " + item.room())
                    .collect(java.util.stream.Collectors.joining("\n"));
        }
        if (own && grades) {
            if (!student) return msg("signIn");
            var rows = portal.grades(user.personId()).stream().limit(5).toList();
            if (rows.isEmpty()) return msg("noGrades");
            return msg("grades") + "\n" + rows.stream()
                    .map(g -> g.course() + " · " + g.assessment() + " · " + NumberFormat.getNumberInstance(PortalMessages.locale()).format(g.score()))
                    .collect(java.util.stream.Collectors.joining("\n"));
        }
        if (own && finance) {
            if (!student) return msg("signIn");
            var profile = portal.student(user.personId());
            var format = NumberFormat.getNumberInstance(PortalMessages.locale());
            format.setMinimumFractionDigits(2);
            return msg("balance") + " " + format.format(profile.contractTotal().subtract(profile.contractPaid())) + " KGS";
        }
        if (attendanceTopic) {
            if (own && !student) return msg("signIn");
            if (!own) return msg("attendanceHelp");
            var summary = (java.util.Map<?, ?>) attendance.summary(user.personId()).get("overall");
            var numbers = NumberFormat.getNumberInstance(PortalMessages.locale());
            return msg("attendance") + " · " + numbers.format(summary.get("total")) + " " + msg("sessions")
                    + (summary.get("rate") == null ? "" : " · " + numbers.format(summary.get("rate")) + "%");
        }
        if (has(q, "password|sign in|reset link|парол|восстанов|сброс|войти|сырсөз|кирүү")) return msg("password");
        if (has(q, "ics|календарь занятий|экспорт распис")) return msg("ics");
        if (has(q, "gpa|кредит|средний балл")) return msg("gpa");
        if (has(q, "assignment|задани|работы студентов|дедлайн|домаш|тапшырм")) return msg(teacher ? "teacherAssign" : "assign");
        if (finance || has(q, "финанс")) return msg(student ? "finance" : user != null && "ADMIN".equals(user.role()) ? "adminFinance" : "otherFinance");
        if (schedule) return msg("schedule");
        if (grades) return msg("gradeHelp");
        if (has(q, "course|курс|семестр|секци|агым")) return msg("course");
        return null;
    }
}
