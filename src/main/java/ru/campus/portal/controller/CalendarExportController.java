package ru.campus.portal.controller;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.service.CalendarExportService;

@RestController
public class CalendarExportController {
    private final CalendarExportService export;

    public CalendarExportController(CalendarExportService export) {
        this.export = export;
    }

    @GetMapping("/api/schedule/week.ics")
    public ResponseEntity<byte[]> week(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                      @AuthenticationPrincipal PortalUserDetails user) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType("text/calendar;charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=campus-week.ics")
                .body(export.week(user, from));
    }
}
