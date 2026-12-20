package ru.campus.portal.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DomainModelTest {
    @Test void sensitiveValuesAreNotIncludedInDiagnosticStrings() {
        var account = new PortalUserDetails(1, "private-login", "private-hash", "STUDENT", 2, "private-name", "private-group", true);
        var student = new Student(2L, "private-name", "private-group", "private-email", BigDecimal.TEN, BigDecimal.ONE, "private-login", true);
        var grade = new Grade(3L, "private-name", "course", 87, "assessment", LocalDate.of(2026, 1, 1));
        assertFalse(account.toString().contains("private"));
        assertFalse(student.toString().contains("private"));
        assertFalse(grade.toString().contains("private"));
        assertEquals(new BigDecimal("9"), student.getDebt());
    }

    @Test void immutableProjectionsRetainValueEquality() {
        var course = new Course(1L, "Algorithms", "Teacher", 3, 20, 5, "");
        var copy = new Course(1L, "Algorithms", "Teacher", 3, 20, 5, "");
        assertEquals(course, copy);
        assertEquals(course.hashCode(), copy.hashCode());
    }
}
