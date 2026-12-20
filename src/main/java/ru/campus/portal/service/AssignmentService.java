package ru.campus.portal.service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import ru.campus.portal.repository.AssignmentRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class AssignmentService {
    private final AssignmentRepository repository;private final SafeUploadService files;private final AuditService audit;private final NotificationService notifications;
    public AssignmentService(AssignmentRepository repository,SafeUploadService files,AuditService audit,NotificationService notifications){this.repository=repository;this.files=files;this.audit=audit;this.notifications=notifications;}

    public List<Map<String,Object>> list(PortalUserDetails user) {
        return switch (user.role()) {
            case "STUDENT" -> repository.studentList(user.personId());
            case "TEACHER" -> repository.teacherList(user.personId());
            case "ADMIN" -> repository.adminList();
            default -> throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        };
    }

    @Transactional public long create(Long courseId,Long offeringId,boolean published,boolean allowResubmission,
            java.math.BigDecimal maxScore,String title,String description,OffsetDateTime dueAt,MultipartFile material,PortalUserDetails actor){
        if(!"TEACHER".equals(actor.role()))throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if((courseId==null)==(offeringId==null))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Выберите курс или поток");
        if(offeringId!=null){
            var ids=repository.lockTeacherOffering(offeringId, actor.personId());
            if(ids.isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            courseId=ids.get(0);
        }else requireTeacherCourse(actor,courseId);
        if(title==null||title.isBlank()||title.length()>180||dueAt==null||!dueAt.isAfter(OffsetDateTime.now()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Укажите заголовок и будущий срок сдачи");
        var stored=material==null||material.isEmpty()?null:files.store(material,"assignments");
        if(stored!=null)cleanupOnRollback(stored);
        Long id=repository.create(courseId, actor.personId(), title.trim(), description==null?"":description.trim(), dueAt, stored==null?null:stored.storageKey(), stored==null?null:stored.originalName(), stored==null?null:stored.mimeType(), stored==null?null:stored.size(), offeringId, published, maxScore, allowResubmission);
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
        var updated=repository.publish(id);
        if(updated.isEmpty())throw new ResponseStatusException(HttpStatus.CONFLICT,"Задание уже опубликовано или срок истёк");
        announce(id,updated.get(0),actor);
        audit.record(actor,"ASSIGNMENT_PUBLISHED","ASSIGNMENT",id,null,Map.of("published",true));
    }

    private void announce(long id,String title,PortalUserDetails actor){
        for(long student:repository.recipients(id))
            notifications.forStudent(student,"NEW_ASSIGNMENT","Новое задание",title,"/assignments","ASSIGNMENT",id,actor.id());
    }
    @Transactional public long submit(long assignmentId,MultipartFile file,String comment,PortalUserDetails student){
        if(!"STUDENT".equals(student.role()))throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        var rows=repository.lockSubmissionAssignment(assignmentId, student.personId());
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        var assignment=rows.get(0);
        List<Map<String,Object>> oldRows=repository.lockSubmission(assignmentId, student.personId());Map<String,Object> old=oldRows.isEmpty()?null:oldRows.get(0);if(old!=null&&(!Boolean.TRUE.equals(assignment.get("allow_resubmission"))||"GRADED".equals(old.get("status"))))throw new ResponseStatusException(HttpStatus.CONFLICT,"Повторная сдача недоступна");
        SafeUploadService.StoredFile stored=files.store(file,"submissions");cleanupOnRollback(stored);String status=Boolean.TRUE.equals(assignment.get("overdue"))?"LATE":"SUBMITTED";
        try{
            Long id=repository.saveSubmission(assignmentId, student.personId(), status, stored.storageKey(), stored.originalName(), stored.mimeType(), stored.size(), comment==null?"":comment.trim());
            if(old!=null){String oldKey=String.valueOf(old.get("storage_key"));TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){@Override public void afterCommit(){files.delete(oldKey);}});}
            audit.record(student,old==null?"ASSIGNMENT_SUBMITTED":"ASSIGNMENT_RESUBMITTED","ASSIGNMENT_SUBMISSION",id,old,Map.of("status",status,"file",stored.originalName()));notifyTeacher(((Number)assignment.get("teacher_id")).longValue(),student.fullName(),String.valueOf(assignment.get("title")),id,student.id());return id;
        }catch(RuntimeException e){files.delete(stored.storageKey());throw e;}
    }
    @Transactional public void gradeSubmission(long submissionId,double score,String comment,PortalUserDetails teacher){
        if(score<0||score>100)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Оценка должна быть от 0 до 100");
        List<Map<String,Object>> rows=repository.lockSubmissionForGrade(submissionId);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Работа не найдена");Map<String,Object> before=rows.get(0);if(!"TEACHER".equals(teacher.role())||((Number)before.get("teacher_id")).longValue()!=teacher.personId())throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        long assignmentId=((Number)before.get("assignment_id")).longValue();
        requireTeacherForAssignment(teacher,assignmentId);
        var max=(java.math.BigDecimal)before.get("max_score");
        validateScore(score,max);
        if(before.get("offering_id")!=null){
            String assessment="Задание #"+assignmentId;
            var gradeIds=repository.saveOfferingGrade(assessment, score, max, assignmentId, before.get("offering_id"), before.get("student_id"));
            if(gradeIds.isEmpty())throw new ResponseStatusException(HttpStatus.CONFLICT,"Запись на поток не найдена");
            audit.record(teacher,"OFFERING_GRADED","OFFERING_GRADE",gradeIds.get(0),null,
                    Map.of("score",score,"maxScore",max,"category","ASSIGNMENT","weight",1,"assessment",assessment));
        }
        repository.gradeSubmission(score, comment==null?"":comment.trim(), submissionId);
        Map<String,Object> after=Map.of("status","GRADED","score",score,"teacherComment",comment==null?"":comment.trim());audit.record(teacher,"ASSIGNMENT_GRADED","ASSIGNMENT_SUBMISSION",submissionId,before,after);
        long studentId=((Number)before.get("student_id")).longValue();notifications.forStudent(studentId,"NEW_GRADE","Задание проверено",String.valueOf(before.get("title"))+" · "+score+" баллов","/assignments","ASSIGNMENT_SUBMISSION",submissionId,teacher.id());
    }
    public List<Map<String,Object>> submissions(long assignmentId,PortalUserDetails teacher){requireTeacherForAssignment(teacher,assignmentId);return repository.submissions(assignmentId);}
    public Download material(long assignmentId,PortalUserDetails user){Map<String,Object> a=assignment(assignmentId);ensureAssignmentAccess(a,user);return download(a.get("material_storage_key"),a.get("material_original_name"),a.get("material_mime_type"));}
    static void validateScore(double score,java.math.BigDecimal max){
        if(!Double.isFinite(score)||score<0||score>max.doubleValue()||java.math.BigDecimal.valueOf(score).stripTrailingZeros().scale()>2)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Проверьте балл и максимум задания");
    }

    public Download submissionFile(long submissionId,PortalUserDetails user){
        var rows=repository.submission(submissionId);
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var row=rows.get(0);
        if("STUDENT".equals(user.role()) && ((Number)row.get("student_id")).longValue()!=user.personId())
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        ensureAssignmentAccess(assignment(((Number)row.get("assignment_id")).longValue()),user);
        return download(row.get("storage_key"),row.get("original_filename"),row.get("mime_type"));
    }
    private Download download(Object key,Object name,Object mime){if(key==null)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Файл не приложен");Path path=files.resolve(String.valueOf(key));if(!Files.isRegularFile(path,java.nio.file.LinkOption.NOFOLLOW_LINKS))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Файл не найден на диске");return new Download(path,String.valueOf(name),String.valueOf(mime));}
    private Map<String,Object> assignment(long id){List<Map<String,Object>> rows=repository.assignment(id);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Задание не найдено");return rows.get(0);}
    private void ensureAssignmentAccess(Map<String,Object> a,PortalUserDetails user){
        long id=((Number)a.get("id")).longValue();
        if("TEACHER".equals(user.role())){requireTeacherForAssignment(user,id);return;}
        if("STUDENT".equals(user.role()) && Boolean.TRUE.equals(repository.isRecipient(user.personId(), id)))return;
        throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    private void requireTeacherCourse(PortalUserDetails user,long courseId){if(!"TEACHER".equals(user.role()))throw new ResponseStatusException(HttpStatus.FORBIDDEN);Integer n=repository.teacherCourseCount(courseId, user.personId());if(n==null||n==0)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Курс не назначен вам");}
    private void requireTeacherForAssignment(PortalUserDetails user,long assignmentId){Integer n=repository.teacherAssignmentCount(assignmentId, user.personId());if(!"TEACHER".equals(user.role())||n==null||n==0)throw new ResponseStatusException(HttpStatus.FORBIDDEN);}
    private void notifyTeacher(long teacherId,String student,String title,long relatedId,long actorId){repository.notifyTeacher(student+" отправил работу «"+title+"».", relatedId, actorId, teacherId);}
    public record Download(Path path,String name,String mimeType){}
}
