package ru.campus.portal.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.service.ScheduleService.Change;
import ru.campus.portal.service.ScheduleService.Slot;
import static org.junit.jupiter.api.Assertions.*;

class ScheduleConflictTest {
    private final LocalDate day = LocalDate.of(2026,12,21);
    private final LocalTime nine = LocalTime.of(9,0), ten = nine.plusHours(1), eleven = ten.plusHours(1);
    private final Slot first = new Slot(1,1,"A","R1",nine,ten);
    private final Slot next = new Slot(2,2,"B","R1",ten,eleven);
    private final Change moved = new Change(2,day,false,null,nine,ten);

    @Test void detectsEachResourceIndependently() {
        assertTrue(first.conflicts(new Slot(2,1,"B","R2",nine,ten)));
        assertTrue(first.conflicts(new Slot(2,2,"A","R2",nine,ten)));
        assertTrue(first.conflicts(new Slot(2,2,"B"," r1 ",nine,ten)));
        assertFalse(first.conflicts(new Slot(2,2,"B","R2",nine,ten)));
        assertFalse(first.conflicts(first));
        assertFalse(first.conflicts(next));
    }

    @Test void movesBlockRecurringAndSingleEdits() {
        var slots = List.of(first,next);
        var ex = assertThrows(ResponseStatusException.class,
                () -> ScheduleService.verifySlots(1,slots,List.of(moved),null));
        assertEquals(409,ex.getStatusCode().value());
        assertThrows(ResponseStatusException.class,
                () -> ScheduleService.verifySlots(2,slots,List.of(moved),day));
    }

    @Test void cancellationsAndRoomChangesReleaseSpace() {
        var slots = List.of(first,next);
        var cancelled = new Change(1,day,true,null,null,null);
        ScheduleService.verifySlots(2,slots,List.of(cancelled,moved),day);
        ScheduleService.verifySlots(2,slots,List.of(new Change(2,day,false,"R2",nine,ten)),day);
    }
}
