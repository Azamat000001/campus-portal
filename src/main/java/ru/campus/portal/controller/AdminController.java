package ru.campus.portal.controller;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.AttendanceService;
import ru.campus.portal.service.AuditService;
import ru.campus.portal.service.NotificationService;

@RestController @RequestMapping("/api/admin")
public class AdminController {
    private final JdbcTemplate db;private final AttendanceService attendance;private final NotificationService notifications;private final AuditService audit;
    public AdminController(JdbcTemplate db,AttendanceService attendance,NotificationService notifications,AuditService audit){this.db=db;this.attendance=attendance;this.notifications=notifications;this.audit=audit;}
    @GetMapping("/finance") public Object finance(){
        Map<String,Object> totals=db.queryForMap("SELECT COALESCE(sum(contract_total),0) AS \"contractTotal\",COALESCE(sum(contract_paid),0) AS \"paidTotal\",COALESCE(sum(contract_total-contract_paid),0) AS \"debtTotal\",COALESCE(round(100.0*sum(contract_paid)/NULLIF(sum(contract_total),0),1),0) AS \"paidPercent\" FROM students");
        List<Map<String,Object>> debtors=db.queryForList("SELECT id,full_name AS \"fullName\",group_name AS \"groupName\",contract_total AS \"contractTotal\",contract_paid AS \"contractPaid\",contract_total-contract_paid AS debt FROM students WHERE contract_total>contract_paid ORDER BY debt DESC");
        return Map.of("totals",totals,"debtors",debtors);
    }
    @GetMapping("/attendance/summary") public Object attendanceSummary(){return attendance.adminSummary();}
    @GetMapping("/groups") public Object groups(){return db.queryForList("SELECT id,group_name AS \"groupName\",program_name AS \"programName\",admission_year AS \"admissionYear\",group_number AS \"groupNumber\",required_credits AS \"requiredCredits\",active FROM student_groups ORDER BY admission_year,group_number");}
    @PostMapping("/announcements") public Object announce(@RequestBody Announcement req,@AuthenticationPrincipal PortalUserDetails actor){
        if(req.title()==null||req.title().isBlank()||req.message()==null||req.message().isBlank())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Укажите заголовок и текст объявления");
        String audience=req.audience()==null?"ALL":req.audience().toUpperCase(Locale.ROOT);if(!List.of("ALL","STUDENTS","TEACHERS").contains(audience))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Недопустимая аудитория");
        notifications.announce(req.title().trim(),req.message().trim(),audience,actor.id());audit.record(actor,"ANNOUNCEMENT_CREATED","NOTIFICATION",null,null,Map.of("title",req.title().trim(),"audience",audience));return Map.of("created",true);
    }
    public record Announcement(String title,String message,String audience){}
}
