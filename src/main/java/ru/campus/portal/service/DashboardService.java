package ru.campus.portal.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import org.springframework.stereotype.Service;
import ru.campus.portal.repository.DashboardRepository;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class DashboardService {
    private final DashboardRepository repository;private final AttendanceService attendance;private final NotificationService notifications;private final ScheduleService schedule;
    public DashboardService(DashboardRepository repository,AttendanceService attendance,NotificationService notifications,ScheduleService schedule){this.repository=repository;this.attendance=attendance;this.notifications=notifications;this.schedule=schedule;}
    public Map<String,Object> student(long studentId,PortalUserDetails user){
        Map<String,Object> academic=repository.studentAcademic(studentId);
        Map<String,Object> student=repository.studentFinance(studentId);
        Map<String,Object> attendanceStats=attendance.summary(studentId);
        List<Map<String,Object>> marks=repository.recentGrades(studentId);
        List<Map<String,Object>> upcoming=nextEvents(user);
        List<Map<String,Object>> recentNotifications=notifications.list(user.id(),5);
        int earned=((Number)academic.get("earned_credits")).intValue(),required=((Number)academic.get("required_credits")).intValue();
        Map<String,Object> kpis=new LinkedHashMap<>();kpis.put("gpa",academic.get("gpa"));kpis.put("earnedCredits",earned);kpis.put("requiredCredits",required);kpis.put("curriculumPercent",required==0?0:Math.min(100,Math.round(earned*100.0/required)));kpis.put("attendancePercent",((Map<?,?>)attendanceStats.get("overall")).get("rate"));kpis.put("debt",student.get("debt"));
        return Map.of("kpis",kpis,"attendance",attendanceStats,"upcoming",upcoming,"recentGrades",marks,"notifications",recentNotifications,"unreadNotifications",notifications.unreadCount(user.id()));
    }
    private List<Map<String,Object>> nextEvents(PortalUserDetails user){
        LocalDate today=LocalDate.now();List<Map<String,Object>> events=convert(schedule.week(user,today,null));
        List<Map<String,Object>> future=events.stream().filter(e->!"CANCELLED".equals(e.get("status"))&&(!LocalDate.parse(String.valueOf(e.get("date"))).isBefore(today))&&(LocalDate.parse(String.valueOf(e.get("date"))).isAfter(today)||LocalTime.parse(String.valueOf(e.get("startsAt"))).isAfter(LocalTime.now()))).limit(5).toList();
        if(!future.isEmpty())return future;
        return convert(schedule.week(user,today.plusWeeks(1),null)).stream().filter(e->!"CANCELLED".equals(e.get("status"))).limit(5).toList();
    }
    private List<Map<String,Object>> convert(List<ru.campus.portal.model.CalendarEvent> events){return events.stream().map(e->{Map<String,Object> m=new LinkedHashMap<>();m.put("scheduleId",e.scheduleId());m.put("courseId",e.courseId());m.put("course",e.course());m.put("teacher",e.teacher());m.put("date",e.date());m.put("startsAt",e.startsAt());m.put("endsAt",e.endsAt());m.put("room",e.room());m.put("status",e.status());return m;}).toList();}

    public Map<String,Object> teacher(PortalUserDetails user) {
        long teacherId = user.personId();
        var courses = repository.teacherCourses(teacherId);
        Long students = repository.teacherStudentCount(teacherId);
        Long pending = repository.teacherPendingCount(teacherId);
        return Map.of("courses", courses, "students", students, "pending", pending,
                "upcoming", nextEvents(user), "notifications", notifications.list(user.id(), 5));
    }
}
