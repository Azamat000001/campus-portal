package ru.campus.portal.service;

import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.service.ScheduleService.Slot;

import static org.junit.jupiter.api.Assertions.*;

class OfferingLessonTest {
    private final LocalDate monday = LocalDate.of(2026,9,7);
    private final LocalTime start = LocalTime.of(9,0);
    private final LocalTime end = LocalTime.of(10,0);

    @Test void inclusiveTermBoundsAndUnboundedLegacy() {
        Map<String,Object> row = Map.of("offering_id",3L,"starts_on",Date.valueOf(monday),
                "ends_on",Date.valueOf(monday.plusWeeks(2)));
        assertFalse(ScheduleService.withinTerm(row,monday.minusDays(1)));
        assertTrue(ScheduleService.withinTerm(row,monday));
        assertTrue(ScheduleService.withinTerm(row,monday.plusWeeks(2)));
        assertFalse(ScheduleService.withinTerm(row,monday.plusWeeks(3)));
        assertTrue(ScheduleService.withinTerm(Map.of(),monday));
    }

    @Test void differentTermsCanReuseRoomTeacherAndGroup() {
        var first = new Slot(1,1,"A","101",start,end,monday,monday.plusWeeks(1));
        var later = new Slot(2,1,"A","101",start,end,monday.plusWeeks(2),monday.plusWeeks(4));
        ScheduleService.verifySlots(1,List.of(first,later),List.of(),null);
        var sameDay = new Slot(3,1,"B","202",start,end,monday.plusWeeks(1),monday.plusWeeks(3));
        assertThrows(ResponseStatusException.class,
                () -> ScheduleService.verifySlots(1,List.of(first,sameDay),List.of(),null));
    }

    @Test void movedSlotOutsideOtherSemesterIsAllowed() {
        var first = new Slot(1,1,"A","101",start,end,monday,monday.plusWeeks(3));
        var later = new Slot(2,1,"B","102",end,end.plusHours(1),monday.plusWeeks(1),monday.plusWeeks(3));
        var move = new ScheduleService.Change(1,monday,false,"101",end,end.plusHours(1));
        ScheduleService.verifySlots(1,List.of(first,later),List.of(move),monday);
    }
}
