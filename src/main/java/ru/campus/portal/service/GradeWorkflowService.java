package ru.campus.portal.service;

import java.util.List;
import java.util.Map;
import ru.campus.portal.repository.LegacyGradeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class GradeWorkflowService {
    private final LegacyGradeRepository grades;private final PortalService portal;private final AuditService audit;private final NotificationService notifications;
    public GradeWorkflowService(LegacyGradeRepository grades,PortalService portal,AuditService audit,NotificationService notifications){this.grades=grades;this.portal=portal;this.audit=audit;this.notifications=notifications;}
    @Transactional public void set(long studentId,long courseId,double score,String assessment,PortalUserDetails actor){
        List<Map<String,Object>> oldRows=grades.snapshots(studentId,courseId,assessment);
        Map<String,Object> before=oldRows.isEmpty()?null:oldRows.get(0);
        portal.grade(studentId,courseId,score,assessment);
        Map<String,Object> after=grades.snapshot(studentId,courseId,assessment);
        long id=((Number)after.get("id")).longValue();
        audit.record(actor,before==null?"GRADE_CREATED":"GRADE_UPDATED","GRADE",id,before,after);
        notifications.forStudent(studentId,"NEW_GRADE",before==null?"Новая оценка":"Оценка обновлена",String.format("%s баллов за работу «%s».",score,assessment),"/grades","GRADE",id,actor.id());
    }
}
