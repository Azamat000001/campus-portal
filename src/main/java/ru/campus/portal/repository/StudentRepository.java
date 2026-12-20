package ru.campus.portal.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import ru.campus.portal.model.Student;

public interface StudentRepository {
    List<Map<String,Object>> debtorsForReminder();
    List<Student> students();
    Student student(long id);
    Integer countStudents();
    BigDecimal totalDebt();
}
