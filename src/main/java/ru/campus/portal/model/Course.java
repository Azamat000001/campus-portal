package ru.campus.portal.model;

public record Course(Long id, String title, String teacher, int credits, int capacity, int enrolled, String description) {}
