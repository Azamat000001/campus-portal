package ru.campus.portal.model;

import java.time.LocalDate;
import java.time.LocalTime;

public record CalendarEvent(long scheduleId,long courseId,String course,String teacher,String groupName,
                            int dayOfWeek,LocalDate date,LocalTime startsAt,LocalTime endsAt,
                            String room,String status,String reason) {}
