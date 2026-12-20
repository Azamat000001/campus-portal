package ru.campus.portal.service;

import ru.campus.portal.exception.BusinessRuleException;
import ru.campus.portal.exception.ConflictException;
import ru.campus.portal.exception.ValidationException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import ru.campus.portal.repository.AttendanceRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class AttendanceService {
    private final AttendanceRepository repository;
    private final AuditService audit;
    private final NotificationService notifications;
    public AttendanceService(AttendanceRepository repository,AuditService audit,NotificationService notifications){this.repository=repository;this.audit=audit;this.notifications=notifications;}

    public List<Map<String,Object>> teacherCourses(long teacherId){return repository.teacherCourses(teacherId);}
    @Transactional
    public List<Map<String,Object>> roster(long teacherId,long scheduleId,LocalDate date){
        Map<String,Object> session=occurrence(teacherId,scheduleId,date);
        date=(LocalDate)session.get("original");
        if(session.get("offering_id")!=null) return repository.offeringRoster(scheduleId, date, session.get("offering_id"));
        return repository.legacyRoster(scheduleId, date, session.get("course_id"), session.get("group_name"));
    }
    @Transactional public int save(long teacherId,long scheduleId,LocalDate date,List<Entry> entries,PortalUserDetails actor){
        if (!"TEACHER".equals(actor.role()) || actor.personId()!=teacherId)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        validateEntries(entries);
        Map<String,Object> session=occurrence(teacherId,scheduleId,date);
        LocalDate actual=date;
        date=(LocalDate)session.get("original");
        Long lessonId = repository.saveLesson(scheduleId, date, actual, session.get("starts_at"), session.get("ends_at"), session.get("room"), session.get("status"));
        long courseId=((Number)session.get("course_id")).longValue();String group=(String)session.get("group_name");
        int saved=0;
        for(Entry e:entries){

            List<Map<String,Object>> enrolled=session.get("offering_id")!=null
                    ?repository.offeringEnrollment(e.studentId(), session.get("offering_id"))
                    :repository.legacyEnrollment(e.studentId(), courseId, group);
            if(enrolled.isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Студент не записан на эту группу курса");
            List<Map<String,Object>> oldRows=repository.previousMark(scheduleId, date, e.studentId());
            Map<String,Object> before=oldRows.isEmpty()?null:oldRows.get(0);
            Long attendanceId=repository.saveMark(lessonId, scheduleId, date, e.studentId(), e.status(), e.note()==null?"":e.note().trim(), actor.id());
            Map<String,Object> after=Map.of("status",e.status(),"note",e.note()==null?"":e.note().trim());
            if(before==null||!before.equals(after)){
                audit.record(actor,before==null?"ATTENDANCE_CREATED":"ATTENDANCE_UPDATED","ATTENDANCE",attendanceId,before,after);
                notifications.forStudent(e.studentId(),"ATTENDANCE_CHANGED","Посещаемость обновлена","Изменена отметка за занятие от "+actual+".","/attendance","ATTENDANCE",attendanceId,actor.id());
            }
            saved++;
        }
        return saved;
    }
    static void validateEntries(List<Entry> entries) {
        var seen = new java.util.HashSet<Long>();
        if (entries == null || entries.isEmpty())
            throw new ValidationException("Нет отметок");
        for (Entry e : entries) {
            if (e == null || e.studentId() <= 0 || !seen.add(e.studentId()) || e.status() == null
                    || !List.of("PRESENT","ABSENT","LATE","EXCUSED").contains(e.status())
                    || (e.note() != null && e.note().length() > 500))
                throw new ValidationException("Проверьте отметки и комментарии");
        }
    }

    private Map<String,Object> occurrence(long teacherId, long scheduleId, LocalDate date) {
        if (date == null || date.isAfter(LocalDate.now(java.time.ZoneId.of("Asia/Bishkek"))))
            throw new ValidationException("Проверьте дату занятия");
        var rows = repository.lockOccurrence(scheduleId);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Занятие не относится к вашим курсам");
        var session = new java.util.HashMap<>(rows.get(0));
        var overrides = repository.lockOverrides(scheduleId, date);
        var change = overrides.isEmpty() ? Map.<String,Object>of() : overrides.get(0);
        Object teacher = change.get("substitute_teacher_id");
        if (teacher==null) teacher=session.get("teacher_id");
        if (!Long.valueOf(teacherId).equals(teacher))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Занятие не относится к вашим курсам");
        LocalDate original = change.isEmpty() ? date : ((java.sql.Date)change.get("class_date")).toLocalDate();
        if (!ScheduleService.withinTerm(session,date) || original.getDayOfWeek().getValue()!=((Number)session.get("day_of_week")).intValue()
                || (change.get("target_date")!=null && !date.equals(((java.sql.Date)change.get("target_date")).toLocalDate())))
            throw new ConflictException("В этот день нет занятия");
        if ("CANCELLED".equals(change.get("status")))
            throw new BusinessRuleException("Занятие отменено на эту дату");
        session.put("original",original);
        session.put("status","SCHEDULED");
        change.forEach((k,v) -> { if (v != null) session.put(k,v); });
        return session;
    }
    public Map<String,Object> summary(long studentId){
        Map<String,Object> overall=repository.overall(studentId);
        overall.put("rate",rate(overall));
        List<Map<String,Object>> byCourse=repository.byCourse(studentId);
        byCourse.forEach(x->x.put("rate",rate(x)));
        var bySemester=repository.bySemester(studentId);
        bySemester.forEach(x->x.put("rate",rate(x)));
        return Map.of("overall",overall,"byCourse",byCourse,"bySemester",bySemester);
    }
    public List<Map<String,Object>> history(long studentId,int requestedLimit){int limit=Math.max(1,Math.min(requestedLimit,100));return repository.history(studentId, limit);}
    public Map<String,Object> adminSummary(){return repository.adminSummary();}
    private double rate(Map<String,Object> summary){long total=((Number)summary.get("total")).longValue(),excused=((Number)summary.get("excused")).longValue(),attended=((Number)summary.get("attended")).longValue();return total==excused?0.0:Math.round(attended*1000.0/(total-excused))/10.0;}
    public record Entry(long studentId,String status,String note){}
}
