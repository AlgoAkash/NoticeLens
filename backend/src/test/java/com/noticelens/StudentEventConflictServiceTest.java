package com.noticelens;

import com.noticelens.controller.ReviewedNoticeController.Notice;
import com.noticelens.extraction.*;
import com.noticelens.service.StudentEventConflictService;
import org.junit.jupiter.api.Test;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class StudentEventConflictServiceTest {
    private final StudentEventConflictService service = new StudentEventConflictService();

    private Notice fixture(String name) throws Exception {
        var path = Path.of("../docs/NoticeLens_Mixed_Campus_Test_Pack/notices", name);
        var doc = new PdfTextExtractor().extract(Files.readAllBytes(path));
        var result = new StructuredNoticeEventExtractor().extract(doc);
        return new Notice(UUID.randomUUID(), name, "QA fixture", doc.text(),
            List.of(), result.events(), List.of(), result.series());
    }

    @Test
    void detectsOneHourWorkshopConflict() throws Exception {
        var notices = List.of(fixture("08_department_submission_revised.pdf"),
            fixture("09_workshop_conflicts.pdf"));
        var result = service.detect(notices, "CSIT", 5);
        assertEquals(1, result.size());
        assertEquals(60, result.getFirst().overlapMinutes());
        assertEquals(LocalDateTime.parse("2027-01-22T11:30"), result.getFirst().overlapStart());
        assertEquals(LocalDateTime.parse("2027-01-22T12:30"), result.getFirst().overlapEnd());
        assertTrue(service.detect(notices, "ECE", 3).isEmpty());
    }

    private Map<String,String> event(String key, String start, String end) {
        return Map.of("eventKey", key, "kind", "date", "subject", key,
            "branch", "CSIT,CSE", "semester", "3,5", "date", "2027-01-22",
            "startTime", start, "endTime", end);
    }

    @Test
    void handlesMultipleAudiencesAndAdjacentSessions() {
        var a = event("session-a", "10:00", "11:00");
        var b = event("session-b", "11:00", "12:00");
        var c = event("session-c", "10:30", "11:00");
        var uncertain = new HashMap<>(event("uncertain", "10:00", "12:00"));
        uncertain.put("reviewIssue", "Unconfirmed time");
        var notice = new Notice(UUID.randomUUID(), "Sessions", "QA", "Test",
            List.of(), List.of(a, b, c, a, uncertain), List.of(), "TEST");
        assertEquals(1, service.detect(List.of(notice), "CSE", 3).size());
        assertEquals(30, service.detect(List.of(notice), "CSIT", 5).getFirst().overlapMinutes());
        assertTrue(service.detect(List.of(notice), "CSIT", 7).isEmpty());
    }
}