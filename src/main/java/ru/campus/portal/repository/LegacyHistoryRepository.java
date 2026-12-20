package ru.campus.portal.repository;

import java.util.*;
import java.time.*;
import java.math.*;

public interface LegacyHistoryRepository {
    List<Map<String,Object>> gradesForStudent(long student);
    List<Map<String,Object>> targetsForStudent(long student);
    List<Long> confirmGrade(long grade, long enrollment, long student, long course, String assessment, BigDecimal score, LocalDate date);
    int recordMapping(long grade, long target, long actor, BigDecimal score, String assessment, LocalDate date);
}
