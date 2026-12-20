package ru.campus.portal.repository;

import java.util.*;
import java.time.*;
import java.math.*;
import ru.campus.portal.service.TermService.Year;
import ru.campus.portal.service.TermService.Semester;

public interface TermRepository {
    List<Year> years();
    List<Semester> semesters();
    Long createYear(String name, LocalDate start, LocalDate end);
    List<Long> createSemester(String name, LocalDate start, LocalDate end, long year);
}
