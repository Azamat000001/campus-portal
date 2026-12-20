package ru.campus.portal.service;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.CalendarEvent;
import ru.campus.portal.model.PortalUserDetails;

import static java.nio.charset.StandardCharsets.UTF_8;

@Service
public class CalendarExportService {
    private static final ZoneId CAMPUS = ZoneId.of("Asia/Bishkek");
    private static final DateTimeFormatter UTC = DateTimeFormatter
            .ofPattern("uuuuMMdd'T'HHmmss'Z'", Locale.ROOT).withZone(ZoneOffset.UTC);
    private final ScheduleService schedule;

    public CalendarExportService(ScheduleService schedule) {
        this.schedule = schedule;
    }

    public byte[] week(PortalUserDetails user, LocalDate from) {
        if (user == null || !("TEACHER".equals(user.role()) || "STUDENT".equals(user.role()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        if (from.getYear() < 2 || from.getYear() > 9998) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        StringBuilder out = new StringBuilder();
        line(out, "BEGIN:VCALENDAR");
        line(out, "VERSION:2.0");
        line(out, "PRODID:-//Campus Portal//Weekly Schedule//RU");
        String stamp = UTC.format(Instant.now());
        for (CalendarEvent event : schedule.week(user, from, null)) {
            if ("CANCELLED".equals(event.status())) continue;
            line(out, "BEGIN:VEVENT");
            line(out, "UID:" + event.scheduleId() + "-" + event.originalDate() + "@campus-portal.local");
            line(out, "DTSTAMP:" + stamp);
            line(out, "DTSTART:" + UTC.format(event.date().atTime(event.startsAt()).atZone(CAMPUS)));
            line(out, "DTEND:" + UTC.format(event.date().atTime(event.endsAt()).atZone(CAMPUS)));
            line(out, "SUMMARY:" + escape(event.course()));
            line(out, "LOCATION:" + escape(event.room()));
            line(out, "END:VEVENT");
        }
        line(out, "END:VCALENDAR");
        return out.toString().getBytes(UTF_8);
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace(",", "\\,").replace(";", "\\;")
                .replace("\r\n", "\n").replace('\r', '\n').replace("\n", "\\n")
                .replaceAll("\\p{Cntrl}", "");
    }

    // RFC 5545 counts UTF-8 octets, including the continuation space.
    private static void line(StringBuilder out, String value) {
        int used = 0;
        for (int i = 0; i < value.length();) {
            int cp = value.codePointAt(i);
            int size = cp < 128 ? 1 : cp < 2048 ? 2 : cp < 65536 ? 3 : 4;
            if (used + size > 75) {
                out.append("\r\n ");
                used = 1;
            }
            out.appendCodePoint(cp);
            used += size;
            i += Character.charCount(cp);
        }
        out.append("\r\n");
    }
}
