package ru.campus.portal.repository;

import java.math.BigDecimal;
import java.util.List;
import ru.campus.portal.model.Student;

public interface StudentRepository {
    List<Student> students();
    Student student(long id);
    Integer countStudents();
    BigDecimal totalDebt();
}
