package ru.campus.portal.service;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class NotificationService {
    private final JdbcTemplate db;
    public NotificationService(JdbcTemplate db) { this.db=db; }

    public List<Map<String,Object>> list(long accountId, int requestedLimit) {
        int limit=Math.max(1,Math.min(requestedLimit,100));
        return db.queryForList("SELECT id,type,title,message,link,related_type AS \"relatedType\",related_id AS \"relatedId\",created_at AS \"createdAt\",read_at AS \"readAt\" FROM notifications WHERE user_account_id=? ORDER BY created_at DESC LIMIT ?",accountId,limit);
    }
    public int unreadCount(long accountId) { Integer count=db.queryForObject("SELECT count(*) FROM notifications WHERE user_account_id=? AND read_at IS NULL",Integer.class,accountId); return count==null?0:count; }
    @Transactional public boolean markRead(long accountId,long notificationId) { return db.update("UPDATE notifications SET read_at=COALESCE(read_at,CURRENT_TIMESTAMP) WHERE id=? AND user_account_id=?",notificationId,accountId)>0; }
    @Transactional public int markAllRead(long accountId) { return db.update("UPDATE notifications SET read_at=CURRENT_TIMESTAMP WHERE user_account_id=? AND read_at IS NULL",accountId); }

    @Transactional public void forStudent(long studentId,String type,String title,String message,String link,String relatedType,Long relatedId,Long actorId) {
        db.update("INSERT INTO notifications(user_account_id,type,title,message,link,related_type,related_id,created_by) SELECT id,?,?,?,?,?,?,? FROM user_accounts WHERE student_id=? AND enabled",type,title,message,link,relatedType,relatedId,actorId,studentId);
    }
    @Transactional public void forStudentOnce(long studentId,String type,String title,String message,String link,String relatedType,Long relatedId,String dedupeKey) {
        db.update("INSERT INTO notifications(user_account_id,type,title,message,link,related_type,related_id,dedupe_key) SELECT id,?,?,?,?,?,?,? FROM user_accounts WHERE student_id=? AND enabled ON CONFLICT(user_account_id,dedupe_key) WHERE dedupe_key IS NOT NULL DO NOTHING",type,title,message,link,relatedType,relatedId,dedupeKey,studentId);
    }
    @Transactional public void forCourseStudents(long courseId,String groupName,String type,String title,String message,String link,String relatedType,Long relatedId,Long actorId) {
        db.update("INSERT INTO notifications(user_account_id,type,title,message,link,related_type,related_id,created_by) SELECT DISTINCT ua.id,?,?,?,?,?,?,? FROM enrollments e JOIN students s ON s.id=e.student_id JOIN user_accounts ua ON ua.student_id=s.id AND ua.enabled WHERE e.course_id=? AND (? IS NULL OR s.group_name=?)",type,title,message,link,relatedType,relatedId,actorId,courseId,groupName,groupName);
    }
    @Transactional public void announce(String title,String message,String audience,Long actorId) {
        String role=switch(audience){case "STUDENTS"->"STUDENT";case "TEACHERS"->"TEACHER";default->null;};
        if(role==null) db.update("INSERT INTO notifications(user_account_id,type,title,message,created_by) SELECT id,'ANNOUNCEMENT',?,?,? FROM user_accounts WHERE enabled",title,message,actorId);
        else db.update("INSERT INTO notifications(user_account_id,type,title,message,created_by) SELECT id,'ANNOUNCEMENT',?,?,? FROM user_accounts WHERE enabled AND role=?",title,message,actorId,role);
    }
}
