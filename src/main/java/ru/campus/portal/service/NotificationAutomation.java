package ru.campus.portal.service;

import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class NotificationAutomation {
    private final JdbcTemplate db;private final NotificationService notifications;
    public NotificationAutomation(JdbcTemplate db,NotificationService notifications){this.db=db;this.notifications=notifications;}
    @Scheduled(cron="0 0 9 * * *",zone="${campus.time-zone:Asia/Bishkek}")
    public void remindAboutDeadlines(){OffsetDateTime now=OffsetDateTime.now();List<Map<String,Object>> due=db.queryForList("SELECT id,course_id,title,due_at FROM assignments WHERE published AND due_at>? AND due_at<=?",now,now.plusHours(24));for(Map<String,Object> a:due){List<Map<String,Object>> students=db.queryForList("SELECT r.student_id FROM assignment_recipients r WHERE r.assignment_id=? AND NOT EXISTS (SELECT 1 FROM assignment_submissions s WHERE s.assignment_id=r.assignment_id AND s.student_id=r.student_id)",a.get("id"));for(Map<String,Object> s:students){long id=((Number)s.get("student_id")).longValue();notifications.forStudentOnce(id,"DEADLINE_REMINDER","Скоро срок сдачи",String.valueOf(a.get("title"))+" — дедлайн в ближайшие 24 часа.","/assignments","ASSIGNMENT",((Number)a.get("id")).longValue(),"assignment:"+a.get("id")+":student:"+id+":deadline");}}}
    @Scheduled(cron="0 0 9 1 * *",zone="${campus.time-zone:Asia/Bishkek}")
    public void remindAboutContractDebt(){String month=YearMonth.now().toString();List<Map<String,Object>> students=db.queryForList("SELECT id,contract_total-contract_paid AS debt FROM students WHERE contract_total>contract_paid");for(Map<String,Object>s:students){long id=((Number)s.get("id")).longValue();notifications.forStudentOnce(id,"PAYMENT_REMINDER","Напоминание об оплате","Остаток по контракту: "+s.get("debt")+" сом.","/finance","CONTRACT",id,"contract:"+id+":"+month);}}
}
