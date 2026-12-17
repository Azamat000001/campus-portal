package ru.campus.portal.model;

import java.time.LocalDate;

public record Grade(Long id, String student, String course, double score, String assessment, LocalDate gradedAt) {}
