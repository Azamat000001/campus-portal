package ru.campus.portal.repository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import ru.campus.portal.model.CalendarEvent;

public interface ScheduleRepository {
    List<CalendarEvent> week(LocalDate start, String role, long personId, String group);
    void lockWrites();
    List<Map<String, Object>> patternForUpdate(long id);
    List<Map<String, Object>> resolveOffering(long offeringId, int weekday);
    boolean groupExists(String group);
    boolean courseExists(long id);
    boolean hasHistory(long id);
    boolean hasAttendance(long id, LocalDate date);
    Long insertPattern(long course, int day, LocalTime start, LocalTime end, String room, String group, Long offering);
    void updatePattern(long id, long course, int day, LocalTime start, LocalTime end, String room, String group);
    void deactivate(long id);
    List<Map<String, Object>> overrides(long id, LocalDate date);
    void saveOverride(long id, LocalDate date, String status, LocalTime start, LocalTime end,
                      String room, String reason, long actor, LocalDate target, Long substitute);
    List<Long> offeringStudents(long offering);
    List<PatternDay> legacyPatternsForCourse(long course);
    List<SlotRow> slots(int weekday);
    boolean effectiveConflict(long id, LocalDate actual);

    record PatternDay(long id, int weekday) {}
    record SlotRow(long id, long teacher, String group, String room, LocalTime start, LocalTime end,
                   LocalDate first, LocalDate last) {}
}
