package ru.campus.portal.service;

import java.time.OffsetDateTime;
import java.time.YearMonth;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ru.campus.portal.repository.AssignmentRepository;
import ru.campus.portal.repository.StudentRepository;

@Component
public class NotificationAutomation {
    private final AssignmentRepository assignments;
    private final StudentRepository students;
    private final NotificationService notifications;

    public NotificationAutomation(AssignmentRepository assignments, StudentRepository students, NotificationService notifications) {
        this.assignments = assignments;
        this.students = students;
        this.notifications = notifications;
    }

    @Scheduled(cron="0 0 9 * * *",zone="${campus.time-zone:Asia/Bishkek}")
    public void remindAboutDeadlines() {
        OffsetDateTime now = OffsetDateTime.now();
        for (var assignment : assignments.upcomingDeadlines(now, now.plusHours(24))) {
            long assignmentId = ((Number) assignment.get("id")).longValue();
            for (var recipient : assignments.unsubmittedRecipients(assignmentId)) {
                long id = ((Number) recipient.get("student_id")).longValue();
                notifications.forStudentOnce(id,"DEADLINE_REMINDER","Скоро срок сдачи",
                        String.valueOf(assignment.get("title"))+" — дедлайн в ближайшие 24 часа.",
                        "/assignments","ASSIGNMENT",assignmentId,"assignment:"+assignmentId+":student:"+id+":deadline");
            }
        }
    }

    @Scheduled(cron="0 0 9 1 * *",zone="${campus.time-zone:Asia/Bishkek}")
    public void remindAboutContractDebt() {
        String month = YearMonth.now().toString();
        for (var student : students.debtorsForReminder()) {
            long id = ((Number) student.get("id")).longValue();
            notifications.forStudentOnce(id,"PAYMENT_REMINDER","Напоминание об оплате",
                    "Остаток по контракту: "+student.get("debt")+" сом.","/finance","CONTRACT",id,"contract:"+id+":"+month);
        }
    }
}
