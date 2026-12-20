package ru.campus.portal.repository;

import java.util.List;
import ru.campus.portal.model.Grade;

public interface LegacyGradeRepository {
    List<Grade> grades(long id);
    List<Grade> allGrades();
    List<Grade> gradesForTeacher(long teacherId);
    void grade(long studentId, long courseId, double score, String assessment);
}
