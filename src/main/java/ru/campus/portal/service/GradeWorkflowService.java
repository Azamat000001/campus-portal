package ru.campus.portal.service;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class GradeWorkflowService {
    private final JdbcTemplate db;private final PortalService portal;private final AuditService audit;private final NotificationService notifications;
    public GradeWorkflowService(JdbcTemplate db,PortalService portal,AuditService audit,NotificationService notifications){this.db=db;this.portal=portal;this.audit=audit;this.notifications=notifications;}
    @Transactional public void set(long studentId,long courseId,double score,String assessment,PortalUserDetails actor){
        List<Map<String,Object>> oldRows=db.queryForList("SELECT id,score,assessment,graded_at FROM grades WHERE student_id=? AND course_id=? AND assessment=?",studentId,courseId,assessment);
        Map<String,Object> before=oldRows.isEmpty()?null:oldRows.get(0);
        portal.grade(studentId,courseId,score,assessment);
        Map<String,Object> after=db.queryForMap("SELECT id,score,assessment,graded_at FROM grades WHERE student_id=? AND course_id=? AND assessment=?",studentId,courseId,assessment);
        long id=((Number)after.get("id")).longValue();
        audit.record(actor,before==null?"GRADE_CREATED":"GRADE_UPDATED","GRADE",id,before,after);
        notifications.forStudent(studentId,"NEW_GRADE",before==null?"Новая оценка":"Оценка обновлена",String.format("%s баллов за работу «%s».",score,assessment),"/grades","GRADE",id,actor.id());
    }
}
