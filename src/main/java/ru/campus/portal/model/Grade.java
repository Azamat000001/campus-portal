package ru.campus.portal.model;

import java.time.LocalDate;

public record Grade(Long id, String student, String course, double score, String assessment, LocalDate gradedAt) {
    @Override public String toString() { return "Grade[id=" + id + "]"; }
}
