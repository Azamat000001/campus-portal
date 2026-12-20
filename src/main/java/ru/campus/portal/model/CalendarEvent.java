package ru.campus.portal.model;

import java.time.LocalDate;
import java.time.LocalTime;

public record CalendarEvent(long scheduleId,long courseId,String course,String teacher,String groupName,
                            int dayOfWeek,LocalDate date,LocalTime startsAt,LocalTime endsAt,
                            String room,String status,String reason,Long offeringId,Long semesterId,LocalDate originalDate,Long substituteTeacherId) {
    public CalendarEvent(long id,long courseId,String course,String teacher,String groupName,int dayOfWeek,
                         LocalDate date,LocalTime startsAt,LocalTime endsAt,String room,String status,String reason) {
        this(id,courseId,course,teacher,groupName,dayOfWeek,date,startsAt,endsAt,room,status,reason,null,null,date,null);
    }
}
