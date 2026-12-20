package ru.campus.portal.repository;

import java.util.*;
import java.time.*;
import java.math.*;
import ru.campus.portal.service.OfferingService.Offering;

public interface OfferingRepository {
    List<Offering> list(String role, long person);
    List<Long> create(long semester, long teacher, int section, int credits, int capacity, long course, long group);
    List<Integer> lockCapacity(long id);
    Long enrollmentCount(long id);
    List<Long> enroll(long id, long student);
    List<Long> unchangedGrade(long id, long teacher, long enrollment, String assessment, BigDecimal score, BigDecimal maxScore, String category, BigDecimal weight);
    int notifyGrade(long actor, long grade);
    List<Map<String,Object>> history(long id, String role, long person);
    record RosterRow(Long enrollmentId, long studentId, String fullName, String assessment, BigDecimal score) {}
    List<RosterRow> roster(long id, String role, long person);
    List<Long> saveGrade(long id, long teacher, long enrollment, String assessment, BigDecimal score, BigDecimal maxScore, String category, BigDecimal weight, boolean defaults);
}
