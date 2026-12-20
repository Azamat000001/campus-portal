package ru.campus.portal.repository;

import java.util.List;
import ru.campus.portal.model.Grade;

public interface LegacyGradeRepository {
    List<java.util.Map<String, Object>> snapshots(long studentId, long courseId, String assessment);
    java.util.Map<String, Object> snapshot(long studentId, long courseId, String assessment);
    List<Grade> grades(long id);
    List<Grade> allGrades();
    List<Grade> gradesForTeacher(long teacherId);
    void grade(long studentId, long courseId, double score, String assessment);
}
