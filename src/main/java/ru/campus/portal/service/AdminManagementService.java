package ru.campus.portal.service;

import java.security.SecureRandom;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import ru.campus.portal.repository.AdminManagementRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class AdminManagementService {
    private final AdminManagementRepository repository;private final PasswordEncoder passwords;private final AuditService audit;private final SecureRandom random=new SecureRandom();
    private final ScheduleService schedule;
    public AdminManagementService(AdminManagementRepository repository,PasswordEncoder passwords,AuditService audit,ScheduleService schedule){this.schedule=schedule;this.repository=repository;this.passwords=passwords;this.audit=audit;}

    @Transactional public Map<String,Object> createStudent(StudentInput input,PortalUserDetails actor){
        Map<String,Object> group=group(input.groupId());int number=nextStudentNumber(input.groupId());
        Long id=repository.createStudent(input.fullName().trim(), group.get("group_name"), input.email().trim().toLowerCase(Locale.ROOT), input.contractTotal(), input.contractPaid(), group.get("admission_year"), group.get("group_number"), number, input.groupId());
        String login=login(group,number),initial=randomPassword();repository.createStudentAccount(login, passwords.encode(initial), id);
        Map<String,Object> after=Map.of("id",id,"fullName",input.fullName().trim(),"group",group.get("group_name"),"login",login);audit.record(actor,"STUDENT_CREATED","STUDENT",id,null,after);
        return Map.of("id",id,"login",login,"temporaryPassword",initial);
    }
    @Transactional public void updateStudent(long id,StudentInput input,PortalUserDetails actor){
        Map<String,Object> before=studentRow(id);
        if (input.contractPaid().compareTo((java.math.BigDecimal)before.get("contract_paid"))!=0)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Внесите оплату через журнал платежей");
        Map<String,Object> group=group(input.groupId());int number;
        if(Objects.equals(((Number)before.get("student_group_id")).longValue(),input.groupId()))number=((Number)before.get("student_number")).intValue();else number=nextStudentNumber(input.groupId());
        repository.updateStudent(input.fullName().trim(), group.get("group_name"), input.email().trim().toLowerCase(Locale.ROOT), input.contractTotal(), input.contractPaid(), group.get("admission_year"), group.get("group_number"), number, input.groupId(), id);
        String newLogin=login(group,number);repository.updateStudentLogin(newLogin, id);
        audit.record(actor,"STUDENT_UPDATED","STUDENT",id,before,Map.of("fullName",input.fullName().trim(),"group",group.get("group_name"),"login",newLogin,"contractTotal",input.contractTotal(),"contractPaid",input.contractPaid()));
    }
    @Transactional public void setStudentEnabled(long id,boolean enabled,PortalUserDetails actor){setEnabled("student_id",id,enabled,actor,"STUDENT");}
    @Transactional public Map<String,Object> createTeacher(TeacherInput input,PortalUserDetails actor){
        Long id=repository.createTeacher(input.fullName().trim(), input.email().trim().toLowerCase(Locale.ROOT));
        String base="teacher."+input.email().substring(0,input.email().indexOf('@')).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]","");String login=base;Integer exists=repository.usernameCount(login);if(exists!=null&&exists>0)login=base+"."+id;
        String initial=randomPassword();repository.createTeacherAccount(login, passwords.encode(initial), id);
        audit.record(actor,"TEACHER_CREATED","TEACHER",id,null,Map.of("fullName",input.fullName().trim(),"login",login));return Map.of("id",id,"login",login,"temporaryPassword",initial);
    }
    @Transactional public void updateTeacher(long id,TeacherInput input,PortalUserDetails actor){Map<String,Object> before=teacherRow(id);repository.updateTeacher(input.fullName().trim(), input.email().trim().toLowerCase(Locale.ROOT), id);audit.record(actor,"TEACHER_UPDATED","TEACHER",id,before,Map.of("fullName",input.fullName().trim(),"email",input.email().trim().toLowerCase(Locale.ROOT)));}
    @Transactional public void setTeacherEnabled(long id,boolean enabled,PortalUserDetails actor){setEnabled("teacher_id",id,enabled,actor,"TEACHER");}
    @Transactional public long createGroup(GroupInput input,PortalUserDetails actor){validateGroupNumbers(input);Long id=repository.createGroup(input.groupName().trim(), input.programName().trim(), input.admissionYear(), input.groupNumber(), input.requiredCredits());audit.record(actor,"GROUP_CREATED","STUDENT_GROUP",id,null,input);return id;}
    @Transactional public void updateGroup(long id,GroupInput input,PortalUserDetails actor){validateGroupNumbers(input);Map<String,Object> before=group(id);String oldName=String.valueOf(before.get("group_name")),newName=input.groupName().trim();repository.updateGroup(newName, input.programName().trim(), input.admissionYear(), input.groupNumber(), input.requiredCredits(), id);repository.updateGroupStudents(newName, input.admissionYear(), input.groupNumber(), id);repository.renameGroupSchedule(newName, oldName);List<Map<String,Object>> members=repository.groupMembers(id);for(Map<String,Object> m:members){String login=String.format(Locale.ROOT,"%02d%02d%02d",input.admissionYear(),input.groupNumber(),((Number)m.get("student_number")).intValue());repository.updateMemberLogin(login, m.get("id"));}audit.record(actor,"GROUP_UPDATED","STUDENT_GROUP",id,before,input);}
    @Transactional public void moveStudent(long studentId,long groupId,PortalUserDetails actor){Map<String,Object> before=studentRow(studentId),group=group(groupId);int number=nextStudentNumber(groupId);repository.moveStudent(group.get("group_name"), group.get("admission_year"), group.get("group_number"), number, groupId, studentId);String login=login(group,number);repository.moveStudentLogin(login, studentId);audit.record(actor,"STUDENT_MOVED_GROUP","STUDENT",studentId,before,Map.of("group",group.get("group_name"),"login",login));}
    @Transactional public void updateCourse(long id,CourseInput input,PortalUserDetails actor){schedule.lockSchedule();Map<String,Object> old=repository.course(id);Integer enrolled=repository.courseEnrollmentCount(id);if(enrolled!=null&&input.capacity()<enrolled)throw new ResponseStatusException(HttpStatus.CONFLICT,"Вместимость не может быть меньше числа записанных студентов");repository.updateCourse(input.title().trim(), input.teacherId(), input.credits(), input.capacity(), input.description()==null?"":input.description().trim(), id);if (old.get("teacher_id")==null || ((Number)old.get("teacher_id")).longValue()!=input.teacherId()) schedule.validateTeacherChange(id);
        audit.record(actor,"COURSE_UPDATED","COURSE",id,old,input);}
    @Transactional public void deactivateCourse(long id,PortalUserDetails actor){Map<String,Object> old=repository.course(id);repository.deactivateCourse(id);audit.record(actor,"COURSE_DEACTIVATED","COURSE",id,old,Map.of("active",false));}
    public List<Map<String,Object>> studentsByCourse(long id){return repository.studentsByCourse(id);}

    private void setEnabled(String column,long id,boolean enabled,PortalUserDetails actor,String type){if(!List.of("student_id","teacher_id").contains(column))throw new IllegalArgumentException("Invalid account relation");List<Map<String,Object>> rows=repository.lockAccount(column,id);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Учётная запись не найдена");boolean old=(Boolean)rows.get(0).get("enabled");repository.setEnabled(column,enabled,id);audit.record(actor,enabled?type+"_UNBLOCKED":type+"_BLOCKED",type,id,Map.of("enabled",old),Map.of("enabled",enabled));}
    private Map<String,Object> group(long id){List<Map<String,Object>> rows=repository.lockGroup(id);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Группа не найдена");return rows.get(0);}
    private Map<String,Object> group(String name){List<Map<String,Object>> rows=repository.groupByName(name);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Группа не найдена");return rows.get(0);}
    private Map<String,Object> studentRow(long id){List<Map<String,Object>> rows=repository.lockStudent(id);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Студент не найден");return rows.get(0);}
    private Map<String,Object> teacherRow(long id){List<Map<String,Object>> rows=repository.teacher(id);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Преподаватель не найден");return rows.get(0);}
    private int nextStudentNumber(long groupId){Integer n=repository.nextStudentNumber(groupId);if(n==null||n>99)throw new ResponseStatusException(HttpStatus.CONFLICT,"В группе закончились двухзначные номера студентов");return n;}
    private String login(Map<String,Object> group,int number){return String.format(Locale.ROOT,"%02d%02d%02d",((Number)group.get("admission_year")).intValue(),((Number)group.get("group_number")).intValue(),number);}
    private String randomPassword(){return UUID.randomUUID().toString().replace("-","").substring(0,12)+"aA1!";}
    private void validateGroupNumbers(GroupInput g){if(g.admissionYear()<0||g.admissionYear()>99||g.groupNumber()<0||g.groupNumber()>99||g.requiredCredits()<1)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Год и номер группы должны быть двузначными, кредиты — положительными");}
    public record StudentInput(String fullName,String email,long groupId,java.math.BigDecimal contractTotal,java.math.BigDecimal contractPaid){}
    public record TeacherInput(String fullName,String email){}
    public record GroupInput(String groupName,String programName,int admissionYear,int groupNumber,int requiredCredits){}
    public record CourseInput(String title,long teacherId,int credits,int capacity,String description){}
}
