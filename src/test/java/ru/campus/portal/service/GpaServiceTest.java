package ru.campus.portal.service;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GpaServiceTest {
    private final GpaService service=new GpaService(null,"0=0,60=1,70=2,80=3,90=4");
    @Test void weightedAndRetaken() {
        var result=service.calculate(List.of(
            new GpaService.Attempt(2,"B",1,3,BigDecimal.valueOf(90)),
            new GpaService.Attempt(2,"B",2,1,BigDecimal.valueOf(70)),
            new GpaService.Attempt(1,"A",1,3,BigDecimal.valueOf(40))));
        assertEquals(new BigDecimal("3.50"),result.cumulativeGpa());
        assertEquals(4,result.credits());
        assertEquals(0,result.semesters().get(1).credits());
        assertEquals(new BigDecimal("0.00"),result.semesters().get(1).gpa());
    }
    @Test void emptyAndInvalid() {
        assertNull(service.calculate(List.of()).cumulativeGpa());
        assertThrows(IllegalArgumentException.class,()->new GpaService(null,"0=0,60=2,70=1"));
        assertThrows(IllegalArgumentException.class,()->new GpaService(null,"60=1"));
    }
}
