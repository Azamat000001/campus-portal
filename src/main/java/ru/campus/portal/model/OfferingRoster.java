package ru.campus.portal.model;

import java.math.BigDecimal;
import java.util.List;

/** Read model of the offering, enrollment and grade relationships. */
public record OfferingRoster(OfferingRef offering, List<Enrollment> enrollments) {
    public OfferingRoster {
        enrollments = List.copyOf(enrollments);
    }

    public record OfferingRef(long id) {}
    public record StudentRef(long id, String fullName) {
        @Override public String toString() { return "StudentRef[id=" + id + "]"; }
    }
    public record Assessment(String name, BigDecimal score) {
        @Override public String toString() { return "Assessment[redacted]"; }
    }

    // The association joins students and offerings and owns its assessments.
    public record Enrollment(long id, OfferingRef offering, StudentRef student, List<Assessment> assessments) {
        public Enrollment {
            assessments = List.copyOf(assessments);
        }
        @Override public String toString() { return "Enrollment[id=" + id + "]"; }
    }
    @Override public String toString() { return "OfferingRoster[offering=" + offering + "]"; }
}
