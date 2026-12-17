package ru.campus.portal.service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class AssignmentService {
    private final JdbcTemplate db;private final SafeUploadService files;private final AuditService audit;private final NotificationService notifications;
    public AssignmentService(JdbcTemplate db,SafeUploadService files,AuditService audit,NotificationService notifications){this.db=db;this.files=files;this.audit=audit;this.notifications=notifications;}

    public List<Map<String,Object>> list(PortalUserDetails user){
        String sql;if("STUDENT".equals(user.role()))sql="""
            SELECT a.id,a.course_id AS \"courseId\",c.title AS course,a.teacher_id AS \"teacherId\",t.full_name AS teacher,a.title,a.description,a.due_at AS \"dueAt\",a.material_original_name AS \"materialName\",CASE WHEN sub.id IS NOT NULL THEN sub.status WHEN a.due_at<CURRENT_TIMESTAMP THEN 'LATE' ELSE 'NEW' END AS status,sub.score,sub.teacher_comment AS \"teacherComment\",sub.submitted_at AS \"submittedAt\"
            FROM assignments a JOIN courses c ON c.id=a.course_id JOIN teachers t ON t.id=a.teacher_id
            JOIN enrollments e ON e.course_id=a.course_id AND e.student_id=? LEFT JOIN assignment_submissions sub ON sub.assignment_id=a.id AND sub.student_id=?
            ORDER BY a.due_at
            """;else if("TEACHER".equals(user.role()))sql="SELECT a.id,a.course_id AS \"courseId\",c.title AS course,a.teacher_id AS \"teacherId\",t.full_name AS teacher,a.title,a.description,a.due_at AS \"dueAt\",a.material_original_name AS \"materialName\",count(sub.id) AS \"submissionCount\" FROM assignments a JOIN courses c ON c.id=a.course_id JOIN teachers t ON t.id=a.teacher_id LEFT JOIN assignment_submissions sub ON sub.assignment_id=a.id WHERE a.teacher_id=? GROUP BY a.id,c.title,t.full_name ORDER BY a.due_at";else sql="SELECT a.id,a.course_id AS \"courseId\",c.title AS course,a.teacher_id AS \"teacherId\",t.full_name AS teacher,a.title,a.description,a.due_at AS \"dueAt\",a.material_original_name AS \"materialName\",count(sub.id) AS \"submissionCount\" FROM assignments a JOIN courses c ON c.id=a.course_id JOIN teachers t ON t.id=a.teacher_id LEFT JOIN assignment_submissions sub ON sub.assignment_id=a.id GROUP BY a.id,c.title,t.full_name ORDER BY a.due_at";
        return "STUDENT".equals(user.role())?db.queryForList(sql,user.personId(),user.personId()):"TEACHER".equals(user.role())?db.queryForList(sql,user.personId()):db.queryForList(sql);
    }
    @Transactional public long create(long courseId,String title,String description,OffsetDateTime dueAt,MultipartFile material,PortalUserDetails actor){
        requireTeacherCourse(actor,courseId);if(title==null||title.isBlank()||title.length()>180||dueAt==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Проверьте заголовок и срок задания");
        SafeUploadService.StoredFile stored=material==null||material.isEmpty()?null:files.store(material,"assignments");
        try{
            Long id=db.queryForObject("INSERT INTO assignments(course_id,teacher_id,title,description,due_at,material_storage_key,material_original_name,material_mime_type,material_size) VALUES (?,?,?,?,?,?,?,?,?) RETURNING id",Long.class,courseId,actor.personId(),title.trim(),description==null?"":description.trim(),dueAt,stored==null?null:stored.storageKey(),stored==null?null:stored.originalName(),stored==null?null:stored.mimeType(),stored==null?null:stored.size());
            notifications.forCourseStudents(courseId,null,"NEW_ASSIGNMENT","Новое задание",title.trim()+" · срок: "+dueAt,"/assignments","ASSIGNMENT",id,actor.id());audit.record(actor,"ASSIGNMENT_CREATED","ASSIGNMENT",id,null,Map.of("courseId",courseId,"title",title.trim(),"dueAt",dueAt));return id;
        }catch(RuntimeException e){if(stored!=null)files.delete(stored.storageKey());throw e;}
    }
    @Transactional public long submit(long assignmentId,MultipartFile file,String comment,PortalUserDetails student){
        if(!"STUDENT".equals(student.role()))throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        Map<String,Object> assignment=assignment(assignmentId);long courseId=((Number)assignment.get("course_id")).longValue();Integer enrolled=db.queryForObject("SELECT count(*) FROM enrollments WHERE student_id=? AND course_id=?",Integer.class,student.personId());if(enrolled==null||enrolled==0)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Вы не записаны на этот курс");
        List<Map<String,Object>> oldRows=db.queryForList("SELECT id,status,storage_key FROM assignment_submissions WHERE assignment_id=? AND student_id=?",assignmentId,student.personId());Map<String,Object> old=oldRows.isEmpty()?null:oldRows.get(0);if(old!=null&&"GRADED".equals(old.get("status")))throw new ResponseStatusException(HttpStatus.CONFLICT,"Преподаватель уже оценил эту работу");
        SafeUploadService.StoredFile stored=files.store(file,"submissions");String status=OffsetDateTime.now().isAfter((OffsetDateTime)assignment.get("due_at"))?"LATE":"SUBMITTED";
        try{
            Long id=db.queryForObject("INSERT INTO assignment_submissions(assignment_id,student_id,status,storage_key,original_filename,mime_type,file_size,student_comment) VALUES (?,?,?,?,?,?,?,?) ON CONFLICT(assignment_id,student_id) DO UPDATE SET status=EXCLUDED.status,storage_key=EXCLUDED.storage_key,original_filename=EXCLUDED.original_filename,mime_type=EXCLUDED.mime_type,file_size=EXCLUDED.file_size,student_comment=EXCLUDED.student_comment,teacher_comment='',score=NULL,submitted_at=CURRENT_TIMESTAMP,graded_at=NULL RETURNING id",Long.class,assignmentId,student.personId(),status,stored.storageKey(),stored.originalName(),stored.mimeType(),stored.size(),comment==null?"":comment.trim());
            if(old!=null){String oldKey=String.valueOf(old.get("storage_key"));TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){@Override public void afterCommit(){files.delete(oldKey);}});}
            audit.record(student,old==null?"ASSIGNMENT_SUBMITTED":"ASSIGNMENT_RESUBMITTED","ASSIGNMENT_SUBMISSION",id,old,Map.of("status",status,"file",stored.originalName()));notifyTeacher(((Number)assignment.get("teacher_id")).longValue(),student.fullName(),String.valueOf(assignment.get("title")),id,student.id());return id;
        }catch(RuntimeException e){files.delete(stored.storageKey());throw e;}
    }
    @Transactional public void gradeSubmission(long submissionId,double score,String comment,PortalUserDetails teacher){
        if(score<0||score>100)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Оценка должна быть от 0 до 100");
        List<Map<String,Object>> rows=db.queryForList("SELECT sub.*,a.teacher_id,a.title FROM assignment_submissions sub JOIN assignments a ON a.id=sub.assignment_id WHERE sub.id=?",submissionId);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Работа не найдена");Map<String,Object> before=rows.get(0);if(!"TEACHER".equals(teacher.role())||((Number)before.get("teacher_id")).longValue()!=teacher.personId())throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        db.update("UPDATE assignment_submissions SET status='GRADED',score=?,teacher_comment=?,graded_at=CURRENT_TIMESTAMP WHERE id=?",score,comment==null?"":comment.trim(),submissionId);
        Map<String,Object> after=Map.of("status","GRADED","score",score,"teacherComment",comment==null?"":comment.trim());audit.record(teacher,"ASSIGNMENT_GRADED","ASSIGNMENT_SUBMISSION",submissionId,before,after);
        long studentId=((Number)before.get("student_id")).longValue();notifications.forStudent(studentId,"NEW_GRADE","Задание проверено",String.valueOf(before.get("title"))+" · "+score+" баллов","/assignments","ASSIGNMENT_SUBMISSION",submissionId,teacher.id());
    }
    public List<Map<String,Object>> submissions(long assignmentId,PortalUserDetails teacher){requireTeacherForAssignment(teacher,assignmentId);return db.queryForList("SELECT sub.id,sub.student_id AS \"studentId\",s.full_name AS student,s.group_name AS \"groupName\",sub.status,sub.original_filename AS \"fileName\",sub.file_size AS \"fileSize\",sub.student_comment AS \"studentComment\",sub.teacher_comment AS \"teacherComment\",sub.score,sub.submitted_at AS \"submittedAt\" FROM assignment_submissions sub JOIN students s ON s.id=sub.student_id WHERE sub.assignment_id=? ORDER BY sub.submitted_at",assignmentId);}
    public Download material(long assignmentId,PortalUserDetails user){Map<String,Object> a=assignment(assignmentId);ensureAssignmentAccess(a,user);return download(a.get("material_storage_key"),a.get("material_original_name"),a.get("material_mime_type"));}
    public Download submissionFile(long submissionId,PortalUserDetails user){List<Map<String,Object>> rows=db.queryForList("SELECT sub.*,a.teacher_id,a.course_id FROM assignment_submissions sub JOIN assignments a ON a.id=sub.assignment_id WHERE sub.id=?",submissionId);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);Map<String,Object> row=rows.get(0);if("STUDENT".equals(user.role())&&((Number)row.get("student_id")).longValue()!=user.personId())throw new ResponseStatusException(HttpStatus.FORBIDDEN);if("TEACHER".equals(user.role())&&((Number)row.get("teacher_id")).longValue()!=user.personId())throw new ResponseStatusException(HttpStatus.FORBIDDEN);return download(row.get("storage_key"),row.get("original_filename"),row.get("mime_type"));}
    private Download download(Object key,Object name,Object mime){if(key==null)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Файл не приложен");Path path=files.resolve(String.valueOf(key));if(!Files.exists(path))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Файл не найден на диске");return new Download(path,String.valueOf(name),String.valueOf(mime));}
    private Map<String,Object> assignment(long id){List<Map<String,Object>> rows=db.queryForList("SELECT a.*,c.title AS course FROM assignments a JOIN courses c ON c.id=a.course_id WHERE a.id=?",id);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Задание не найдено");return rows.get(0);}
    private void ensureAssignmentAccess(Map<String,Object> a,PortalUserDetails user){if("ADMIN".equals(user.role()))return;if("TEACHER".equals(user.role())&&((Number)a.get("teacher_id")).longValue()==user.personId())return;if("STUDENT".equals(user.role())){Integer n=db.queryForObject("SELECT count(*) FROM enrollments WHERE student_id=? AND course_id=?",Integer.class,user.personId(),a.get("course_id"));if(n!=null&&n>0)return;}throw new ResponseStatusException(HttpStatus.FORBIDDEN);}
    private void requireTeacherCourse(PortalUserDetails user,long courseId){if(!"TEACHER".equals(user.role()))throw new ResponseStatusException(HttpStatus.FORBIDDEN);Integer n=db.queryForObject("SELECT count(*) FROM courses WHERE id=? AND teacher_id=? AND active",Integer.class,courseId,user.personId());if(n==null||n==0)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Курс не назначен вам");}
    private void requireTeacherForAssignment(PortalUserDetails user,long assignmentId){Integer n=db.queryForObject("SELECT count(*) FROM assignments WHERE id=? AND teacher_id=?",Integer.class,assignmentId,user.personId());if(!"TEACHER".equals(user.role())||n==null||n==0)throw new ResponseStatusException(HttpStatus.FORBIDDEN);}
    private void notifyTeacher(long teacherId,String student,String title,long relatedId,long actorId){db.update("INSERT INTO notifications(user_account_id,type,title,message,link,related_type,related_id,created_by) SELECT id,'ASSIGNMENT_SUBMITTED','Работа отправлена',?, '/assignments','ASSIGNMENT_SUBMISSION',?,? FROM user_accounts WHERE teacher_id=? AND enabled",student+" отправил работу «"+title+"».",relatedId,actorId,teacherId);}
    public record Download(Path path,String name,String mimeType){}
}
