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
        String base = """
            SELECT a.id,a.course_id AS "courseId",a.offering_id AS "offeringId",a.max_score AS "maxScore",
                a.allow_resubmission AS "allowResubmission",a.published,c.title AS course,a.teacher_id AS "teacherId",
                t.full_name AS teacher,a.title,a.description,a.due_at AS "dueAt",a.material_original_name AS "materialName",
            """;
        String joins = """
            FROM assignments a JOIN courses c ON c.id=a.course_id JOIN teachers t ON t.id=a.teacher_id
            LEFT JOIN course_offerings o ON o.id=a.offering_id
            """;
        if ("STUDENT".equals(user.role())) return db.queryForList(base + """
            sub.id AS "submissionId",COALESCE(sub.status,CASE WHEN a.due_at<CURRENT_TIMESTAMP THEN 'LATE' ELSE 'NEW' END) AS status,
            sub.score,sub.teacher_comment AS "teacherComment",sub.submitted_at AS "submittedAt"
            """ + joins + """
            JOIN assignment_recipients r ON r.assignment_id=a.id AND r.student_id=?
            LEFT JOIN assignment_submissions sub ON sub.assignment_id=a.id AND sub.student_id=r.student_id
            ORDER BY a.due_at
            """,user.personId());
        String staff=base+" (SELECT count(*) FROM assignment_submissions sub WHERE sub.assignment_id=a.id) AS \"submissionCount\" "+joins;
        if("TEACHER".equals(user.role())) return db.queryForList(staff+
                " WHERE a.teacher_id=? AND COALESCE(o.teacher_id,c.teacher_id)=a.teacher_id ORDER BY a.due_at",user.personId());
        if("ADMIN".equals(user.role())) return db.queryForList(staff+" ORDER BY a.due_at");
        throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    @Transactional public long create(Long courseId,Long offeringId,boolean published,boolean allowResubmission,
            java.math.BigDecimal maxScore,String title,String description,OffsetDateTime dueAt,MultipartFile material,PortalUserDetails actor){
        if(!"TEACHER".equals(actor.role()))throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if((courseId==null)==(offeringId==null))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Выберите курс или поток");
        if(offeringId!=null){
            var ids=db.queryForList("SELECT course_id FROM course_offerings WHERE id=? AND teacher_id=? FOR SHARE",
                    Long.class,offeringId,actor.personId());
            if(ids.isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            courseId=ids.get(0);
        }else requireTeacherCourse(actor,courseId);
        if(title==null||title.isBlank()||title.length()>180||dueAt==null||!dueAt.isAfter(OffsetDateTime.now()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Укажите заголовок и будущий срок сдачи");
        var stored=material==null||material.isEmpty()?null:files.store(material,"assignments");
        if(stored!=null)cleanupOnRollback(stored);
        Long id=db.queryForObject("""
            INSERT INTO assignments(course_id,teacher_id,title,description,due_at,material_storage_key,material_original_name,
            material_mime_type,material_size,offering_id,published,max_score,allow_resubmission)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?) RETURNING id
            """,Long.class,courseId,actor.personId(),title.trim(),description==null?"":description.trim(),dueAt,
                stored==null?null:stored.storageKey(),stored==null?null:stored.originalName(),stored==null?null:stored.mimeType(),
                stored==null?null:stored.size(),offeringId,published,maxScore,allowResubmission);
        if(published)announce(id,title,actor);
        audit.record(actor,"ASSIGNMENT_CREATED","ASSIGNMENT",id,null,Map.of("courseId",courseId,"title",title,"published",published));
        return id;
    }

    private void cleanupOnRollback(SafeUploadService.StoredFile stored){
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){
            @Override public void afterCompletion(int status){
                if(status==STATUS_ROLLED_BACK)files.delete(stored.storageKey());
            }
        });
    }

    @Transactional public void publish(long id,PortalUserDetails actor){
        requireTeacherForAssignment(actor,id);
        var updated=db.queryForList("""
            UPDATE assignments SET published=true,updated_at=CURRENT_TIMESTAMP
            WHERE id=? AND NOT published AND due_at>CURRENT_TIMESTAMP RETURNING title
            """,String.class,id);
        if(updated.isEmpty())throw new ResponseStatusException(HttpStatus.CONFLICT,"Задание уже опубликовано или срок истёк");
        announce(id,updated.get(0),actor);
        audit.record(actor,"ASSIGNMENT_PUBLISHED","ASSIGNMENT",id,null,Map.of("published",true));
    }

    private void announce(long id,String title,PortalUserDetails actor){
        for(long student:db.queryForList("SELECT student_id FROM assignment_recipients WHERE assignment_id=?",Long.class,id))
            notifications.forStudent(student,"NEW_ASSIGNMENT","Новое задание",title,"/assignments","ASSIGNMENT",id,actor.id());
    }
    @Transactional public long submit(long assignmentId,MultipartFile file,String comment,PortalUserDetails student){
        if(!"STUDENT".equals(student.role()))throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        var rows=db.queryForList("""
            SELECT a.*,a.due_at<clock_timestamp() AS overdue FROM assignments a
            JOIN assignment_recipients r ON r.assignment_id=a.id WHERE a.id=? AND r.student_id=? FOR UPDATE OF a
            """,assignmentId,student.personId());
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        var assignment=rows.get(0);
        List<Map<String,Object>> oldRows=db.queryForList("SELECT id,status,storage_key FROM assignment_submissions WHERE assignment_id=? AND student_id=? FOR UPDATE",assignmentId,student.personId());Map<String,Object> old=oldRows.isEmpty()?null:oldRows.get(0);if(old!=null&&(!Boolean.TRUE.equals(assignment.get("allow_resubmission"))||"GRADED".equals(old.get("status"))))throw new ResponseStatusException(HttpStatus.CONFLICT,"Повторная сдача недоступна");
        SafeUploadService.StoredFile stored=files.store(file,"submissions");cleanupOnRollback(stored);String status=Boolean.TRUE.equals(assignment.get("overdue"))?"LATE":"SUBMITTED";
        try{
            Long id=db.queryForObject("INSERT INTO assignment_submissions(assignment_id,student_id,status,storage_key,original_filename,mime_type,file_size,student_comment) VALUES (?,?,?,?,?,?,?,?) ON CONFLICT(assignment_id,student_id) DO UPDATE SET status=EXCLUDED.status,storage_key=EXCLUDED.storage_key,original_filename=EXCLUDED.original_filename,mime_type=EXCLUDED.mime_type,file_size=EXCLUDED.file_size,student_comment=EXCLUDED.student_comment,teacher_comment='',score=NULL,submitted_at=CURRENT_TIMESTAMP,graded_at=NULL RETURNING id",Long.class,assignmentId,student.personId(),status,stored.storageKey(),stored.originalName(),stored.mimeType(),stored.size(),comment==null?"":comment.trim());
            if(old!=null){String oldKey=String.valueOf(old.get("storage_key"));TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){@Override public void afterCommit(){files.delete(oldKey);}});}
            audit.record(student,old==null?"ASSIGNMENT_SUBMITTED":"ASSIGNMENT_RESUBMITTED","ASSIGNMENT_SUBMISSION",id,old,Map.of("status",status,"file",stored.originalName()));notifyTeacher(((Number)assignment.get("teacher_id")).longValue(),student.fullName(),String.valueOf(assignment.get("title")),id,student.id());return id;
        }catch(RuntimeException e){files.delete(stored.storageKey());throw e;}
    }
    @Transactional public void gradeSubmission(long submissionId,double score,String comment,PortalUserDetails teacher){
        if(score<0||score>100)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Оценка должна быть от 0 до 100");
        List<Map<String,Object>> rows=db.queryForList("SELECT sub.*,a.teacher_id,a.title,a.offering_id,a.max_score FROM assignment_submissions sub JOIN assignments a ON a.id=sub.assignment_id WHERE sub.id=? FOR UPDATE OF sub",submissionId);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Работа не найдена");Map<String,Object> before=rows.get(0);if(!"TEACHER".equals(teacher.role())||((Number)before.get("teacher_id")).longValue()!=teacher.personId())throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        long assignmentId=((Number)before.get("assignment_id")).longValue();
        requireTeacherForAssignment(teacher,assignmentId);
        var max=(java.math.BigDecimal)before.get("max_score");
        validateScore(score,max);
        if(before.get("offering_id")!=null){
            String assessment="Задание #"+assignmentId;
            var gradeIds=db.queryForList("""
                INSERT INTO offering_grades(enrollment_id,assessment,score,max_score,category,weight,assignment_id)
                SELECT id,?,?,?,'ASSIGNMENT',1,? FROM offering_enrollments WHERE offering_id=? AND student_id=?
                ON CONFLICT(enrollment_id,assignment_id) DO UPDATE SET score=excluded.score,
                    max_score=excluded.max_score,graded_at=CURRENT_TIMESTAMP RETURNING id
                """, Long.class,assessment,score,max,assignmentId,before.get("offering_id"),before.get("student_id"));
            if(gradeIds.isEmpty())throw new ResponseStatusException(HttpStatus.CONFLICT,"Запись на поток не найдена");
            audit.record(teacher,"OFFERING_GRADED","OFFERING_GRADE",gradeIds.get(0),null,
                    Map.of("score",score,"maxScore",max,"category","ASSIGNMENT","weight",1,"assessment",assessment));
        }
        db.update("UPDATE assignment_submissions SET status='GRADED',score=?,teacher_comment=?,graded_at=CURRENT_TIMESTAMP WHERE id=?",score,comment==null?"":comment.trim(),submissionId);
        Map<String,Object> after=Map.of("status","GRADED","score",score,"teacherComment",comment==null?"":comment.trim());audit.record(teacher,"ASSIGNMENT_GRADED","ASSIGNMENT_SUBMISSION",submissionId,before,after);
        long studentId=((Number)before.get("student_id")).longValue();notifications.forStudent(studentId,"NEW_GRADE","Задание проверено",String.valueOf(before.get("title"))+" · "+score+" баллов","/assignments","ASSIGNMENT_SUBMISSION",submissionId,teacher.id());
    }
    public List<Map<String,Object>> submissions(long assignmentId,PortalUserDetails teacher){requireTeacherForAssignment(teacher,assignmentId);return db.queryForList("SELECT sub.id,sub.student_id AS \"studentId\",s.full_name AS student,s.group_name AS \"groupName\",sub.status,sub.original_filename AS \"fileName\",sub.file_size AS \"fileSize\",sub.student_comment AS \"studentComment\",sub.teacher_comment AS \"teacherComment\",sub.score,sub.submitted_at AS \"submittedAt\" FROM assignment_submissions sub JOIN students s ON s.id=sub.student_id WHERE sub.assignment_id=? ORDER BY sub.submitted_at",assignmentId);}
    public Download material(long assignmentId,PortalUserDetails user){Map<String,Object> a=assignment(assignmentId);ensureAssignmentAccess(a,user);return download(a.get("material_storage_key"),a.get("material_original_name"),a.get("material_mime_type"));}
    static void validateScore(double score,java.math.BigDecimal max){
        if(!Double.isFinite(score)||score<0||score>max.doubleValue()||java.math.BigDecimal.valueOf(score).stripTrailingZeros().scale()>2)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Проверьте балл и максимум задания");
    }

    public Download submissionFile(long submissionId,PortalUserDetails user){
        var rows=db.queryForList("SELECT * FROM assignment_submissions WHERE id=?",submissionId);
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var row=rows.get(0);
        if("STUDENT".equals(user.role()) && ((Number)row.get("student_id")).longValue()!=user.personId())
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        ensureAssignmentAccess(assignment(((Number)row.get("assignment_id")).longValue()),user);
        return download(row.get("storage_key"),row.get("original_filename"),row.get("mime_type"));
    }
    private Download download(Object key,Object name,Object mime){if(key==null)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Файл не приложен");Path path=files.resolve(String.valueOf(key));if(!Files.isRegularFile(path,java.nio.file.LinkOption.NOFOLLOW_LINKS))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Файл не найден на диске");return new Download(path,String.valueOf(name),String.valueOf(mime));}
    private Map<String,Object> assignment(long id){List<Map<String,Object>> rows=db.queryForList("SELECT a.*,c.title AS course FROM assignments a JOIN courses c ON c.id=a.course_id WHERE a.id=?",id);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Задание не найдено");return rows.get(0);}
    private void ensureAssignmentAccess(Map<String,Object> a,PortalUserDetails user){
        long id=((Number)a.get("id")).longValue();
        if("TEACHER".equals(user.role())){requireTeacherForAssignment(user,id);return;}
        if("STUDENT".equals(user.role()) && Boolean.TRUE.equals(db.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM assignment_recipients WHERE student_id=? AND assignment_id=?)",
                Boolean.class,user.personId(),id)))return;
        throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    private void requireTeacherCourse(PortalUserDetails user,long courseId){if(!"TEACHER".equals(user.role()))throw new ResponseStatusException(HttpStatus.FORBIDDEN);Integer n=db.queryForObject("SELECT count(*) FROM courses WHERE id=? AND teacher_id=? AND active",Integer.class,courseId,user.personId());if(n==null||n==0)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Курс не назначен вам");}
    private void requireTeacherForAssignment(PortalUserDetails user,long assignmentId){Integer n=db.queryForObject("SELECT count(*) FROM assignments a JOIN courses c ON c.id=a.course_id LEFT JOIN course_offerings o ON o.id=a.offering_id WHERE a.id=? AND a.teacher_id=? AND COALESCE(o.teacher_id,c.teacher_id)=a.teacher_id",Integer.class,assignmentId,user.personId());if(!"TEACHER".equals(user.role())||n==null||n==0)throw new ResponseStatusException(HttpStatus.FORBIDDEN);}
    private void notifyTeacher(long teacherId,String student,String title,long relatedId,long actorId){db.update("INSERT INTO notifications(user_account_id,type,title,message,link,related_type,related_id,created_by) SELECT id,'ASSIGNMENT_SUBMITTED','Работа отправлена',?, '/assignments','ASSIGNMENT_SUBMISSION',?,? FROM user_accounts WHERE teacher_id=? AND enabled",student+" отправил работу «"+title+"».",relatedId,actorId,teacherId);}
    public record Download(Path path,String name,String mimeType){}
}
