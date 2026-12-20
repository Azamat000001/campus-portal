package ru.campus.portal.service;

import java.security.SecureRandom;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class AdminManagementService {
    private final JdbcTemplate db;private final PasswordEncoder passwords;private final AuditService audit;private final SecureRandom random=new SecureRandom();
    private final ScheduleService schedule;
    public AdminManagementService(JdbcTemplate db,PasswordEncoder passwords,AuditService audit,ScheduleService schedule){this.schedule=schedule;this.db=db;this.passwords=passwords;this.audit=audit;}

    @Transactional public Map<String,Object> createStudent(StudentInput input,PortalUserDetails actor){
        Map<String,Object> group=group(input.groupId());int number=nextStudentNumber(input.groupId());
        Long id=db.queryForObject("INSERT INTO students(full_name,group_name,email,contract_total,contract_paid,admission_year,group_number,student_number,student_group_id) VALUES (?,?,?,?,?,?,?,?,?) RETURNING id",Long.class,input.fullName().trim(),group.get("group_name"),input.email().trim().toLowerCase(Locale.ROOT),input.contractTotal(),input.contractPaid(),group.get("admission_year"),group.get("group_number"),number,input.groupId());
        String login=login(group,number),initial=randomPassword();db.update("INSERT INTO user_accounts(username,password_hash,role,student_id) VALUES (?,?,'STUDENT',?)",login,passwords.encode(initial),id);
        Map<String,Object> after=Map.of("id",id,"fullName",input.fullName().trim(),"group",group.get("group_name"),"login",login);audit.record(actor,"STUDENT_CREATED","STUDENT",id,null,after);
        return Map.of("id",id,"login",login,"temporaryPassword",initial);
    }
    @Transactional public void updateStudent(long id,StudentInput input,PortalUserDetails actor){
        Map<String,Object> before=studentRow(id);
        if (input.contractPaid().compareTo((java.math.BigDecimal)before.get("contract_paid"))!=0)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Внесите оплату через журнал платежей");
        Map<String,Object> group=group(input.groupId());int number;
        if(Objects.equals(((Number)before.get("student_group_id")).longValue(),input.groupId()))number=((Number)before.get("student_number")).intValue();else number=nextStudentNumber(input.groupId());
        db.update("UPDATE students SET full_name=?,group_name=?,email=?,contract_total=?,contract_paid=?,admission_year=?,group_number=?,student_number=?,student_group_id=? WHERE id=?",input.fullName().trim(),group.get("group_name"),input.email().trim().toLowerCase(Locale.ROOT),input.contractTotal(),input.contractPaid(),group.get("admission_year"),group.get("group_number"),number,input.groupId(),id);
        String newLogin=login(group,number);db.update("UPDATE user_accounts SET username=? WHERE student_id=?",newLogin,id);
        audit.record(actor,"STUDENT_UPDATED","STUDENT",id,before,Map.of("fullName",input.fullName().trim(),"group",group.get("group_name"),"login",newLogin,"contractTotal",input.contractTotal(),"contractPaid",input.contractPaid()));
    }
    @Transactional public void setStudentEnabled(long id,boolean enabled,PortalUserDetails actor){setEnabled("student_id",id,enabled,actor,"STUDENT");}
    @Transactional public Map<String,Object> createTeacher(TeacherInput input,PortalUserDetails actor){
        Long id=db.queryForObject("INSERT INTO teachers(full_name,email) VALUES (?,?) RETURNING id",Long.class,input.fullName().trim(),input.email().trim().toLowerCase(Locale.ROOT));
        String base="teacher."+input.email().substring(0,input.email().indexOf('@')).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]","");String login=base;Integer exists=db.queryForObject("SELECT count(*) FROM user_accounts WHERE username=?",Integer.class,login);if(exists!=null&&exists>0)login=base+"."+id;
        String initial=randomPassword();db.update("INSERT INTO user_accounts(username,password_hash,role,teacher_id) VALUES (?,?,'TEACHER',?)",login,passwords.encode(initial),id);
        audit.record(actor,"TEACHER_CREATED","TEACHER",id,null,Map.of("fullName",input.fullName().trim(),"login",login));return Map.of("id",id,"login",login,"temporaryPassword",initial);
    }
    @Transactional public void updateTeacher(long id,TeacherInput input,PortalUserDetails actor){Map<String,Object> before=teacherRow(id);db.update("UPDATE teachers SET full_name=?,email=? WHERE id=?",input.fullName().trim(),input.email().trim().toLowerCase(Locale.ROOT),id);audit.record(actor,"TEACHER_UPDATED","TEACHER",id,before,Map.of("fullName",input.fullName().trim(),"email",input.email().trim().toLowerCase(Locale.ROOT)));}
    @Transactional public void setTeacherEnabled(long id,boolean enabled,PortalUserDetails actor){setEnabled("teacher_id",id,enabled,actor,"TEACHER");}
    @Transactional public long createGroup(GroupInput input,PortalUserDetails actor){validateGroupNumbers(input);Long id=db.queryForObject("INSERT INTO student_groups(group_name,program_name,admission_year,group_number,required_credits) VALUES (?,?,?,?,?) RETURNING id",Long.class,input.groupName().trim(),input.programName().trim(),input.admissionYear(),input.groupNumber(),input.requiredCredits());audit.record(actor,"GROUP_CREATED","STUDENT_GROUP",id,null,input);return id;}
    @Transactional public void updateGroup(long id,GroupInput input,PortalUserDetails actor){validateGroupNumbers(input);Map<String,Object> before=group(id);String oldName=String.valueOf(before.get("group_name")),newName=input.groupName().trim();db.update("UPDATE student_groups SET group_name=?,program_name=?,admission_year=?,group_number=?,required_credits=? WHERE id=?",newName,input.programName().trim(),input.admissionYear(),input.groupNumber(),input.requiredCredits(),id);db.update("UPDATE students SET group_name=?,admission_year=?,group_number=? WHERE student_group_id=?",newName,input.admissionYear(),input.groupNumber(),id);db.update("UPDATE schedule SET group_name=? WHERE group_name=?",newName,oldName);List<Map<String,Object>> members=db.queryForList("SELECT id,student_number FROM students WHERE student_group_id=? ORDER BY student_number",id);for(Map<String,Object> m:members){String login=String.format(Locale.ROOT,"%02d%02d%02d",input.admissionYear(),input.groupNumber(),((Number)m.get("student_number")).intValue());db.update("UPDATE user_accounts SET username=? WHERE student_id=?",login,m.get("id"));}audit.record(actor,"GROUP_UPDATED","STUDENT_GROUP",id,before,input);}
    @Transactional public void moveStudent(long studentId,long groupId,PortalUserDetails actor){Map<String,Object> before=studentRow(studentId),group=group(groupId);int number=nextStudentNumber(groupId);db.update("UPDATE students SET group_name=?,admission_year=?,group_number=?,student_number=?,student_group_id=? WHERE id=?",group.get("group_name"),group.get("admission_year"),group.get("group_number"),number,groupId,studentId);String login=login(group,number);db.update("UPDATE user_accounts SET username=? WHERE student_id=?",login,studentId);audit.record(actor,"STUDENT_MOVED_GROUP","STUDENT",studentId,before,Map.of("group",group.get("group_name"),"login",login));}
    @Transactional public void updateCourse(long id,CourseInput input,PortalUserDetails actor){schedule.lockSchedule();Map<String,Object> old=db.queryForMap("SELECT * FROM courses WHERE id=?",id);Integer enrolled=db.queryForObject("SELECT count(*) FROM enrollments WHERE course_id=?",Integer.class,id);if(enrolled!=null&&input.capacity()<enrolled)throw new ResponseStatusException(HttpStatus.CONFLICT,"Вместимость не может быть меньше числа записанных студентов");db.update("UPDATE courses SET title=?,teacher_id=?,credits=?,capacity=?,description=? WHERE id=?",input.title().trim(),input.teacherId(),input.credits(),input.capacity(),input.description()==null?"":input.description().trim(),id);if (old.get("teacher_id")==null || ((Number)old.get("teacher_id")).longValue()!=input.teacherId()) schedule.validateTeacherChange(id);
        audit.record(actor,"COURSE_UPDATED","COURSE",id,old,input);}
    @Transactional public void deactivateCourse(long id,PortalUserDetails actor){Map<String,Object> old=db.queryForMap("SELECT * FROM courses WHERE id=?",id);db.update("UPDATE courses SET active=FALSE WHERE id=?",id);audit.record(actor,"COURSE_DEACTIVATED","COURSE",id,old,Map.of("active",false));}
    public List<Map<String,Object>> studentsByCourse(long id){return db.queryForList("SELECT s.id,s.full_name AS \"fullName\",s.group_name AS \"groupName\",s.email FROM enrollments e JOIN students s ON s.id=e.student_id WHERE e.course_id=? ORDER BY s.full_name",id);}

    private void setEnabled(String column,long id,boolean enabled,PortalUserDetails actor,String type){if(!List.of("student_id","teacher_id").contains(column))throw new IllegalArgumentException("Invalid account relation");List<Map<String,Object>> rows=db.queryForList("SELECT enabled FROM user_accounts WHERE "+column+"=? FOR UPDATE",id);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Учётная запись не найдена");boolean old=(Boolean)rows.get(0).get("enabled");db.update("UPDATE user_accounts SET enabled=? WHERE "+column+"=?",enabled,id);audit.record(actor,enabled?type+"_UNBLOCKED":type+"_BLOCKED",type,id,Map.of("enabled",old),Map.of("enabled",enabled));}
    private Map<String,Object> group(long id){List<Map<String,Object>> rows=db.queryForList("SELECT * FROM student_groups WHERE id=? FOR UPDATE",id);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Группа не найдена");return rows.get(0);}
    private Map<String,Object> group(String name){List<Map<String,Object>> rows=db.queryForList("SELECT * FROM student_groups WHERE group_name=?",name);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Группа не найдена");return rows.get(0);}
    private Map<String,Object> studentRow(long id){List<Map<String,Object>> rows=db.queryForList("SELECT * FROM students WHERE id=? FOR UPDATE",id);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Студент не найден");return rows.get(0);}
    private Map<String,Object> teacherRow(long id){List<Map<String,Object>> rows=db.queryForList("SELECT * FROM teachers WHERE id=?",id);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Преподаватель не найден");return rows.get(0);}
    private int nextStudentNumber(long groupId){Integer n=db.queryForObject("SELECT COALESCE(max(student_number),0)+1 FROM students WHERE student_group_id=?",Integer.class,groupId);if(n==null||n>99)throw new ResponseStatusException(HttpStatus.CONFLICT,"В группе закончились двухзначные номера студентов");return n;}
    private String login(Map<String,Object> group,int number){return String.format(Locale.ROOT,"%02d%02d%02d",((Number)group.get("admission_year")).intValue(),((Number)group.get("group_number")).intValue(),number);}
    private String randomPassword(){return UUID.randomUUID().toString().replace("-","").substring(0,12)+"aA1!";}
    private void validateGroupNumbers(GroupInput g){if(g.admissionYear()<0||g.admissionYear()>99||g.groupNumber()<0||g.groupNumber()>99||g.requiredCredits()<1)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Год и номер группы должны быть двузначными, кредиты — положительными");}
    public record StudentInput(String fullName,String email,long groupId,java.math.BigDecimal contractTotal,java.math.BigDecimal contractPaid){}
    public record TeacherInput(String fullName,String email){}
    public record GroupInput(String groupName,String programName,int admissionYear,int groupNumber,int requiredCredits){}
    public record CourseInput(String title,long teacherId,int credits,int capacity,String description){}
}
