package ru.campus.portal.model;

import java.time.LocalTime;

public record ScheduleItem(Long id, String course, String teacher, int dayOfWeek, LocalTime startsAt, LocalTime endsAt, String room) {}
