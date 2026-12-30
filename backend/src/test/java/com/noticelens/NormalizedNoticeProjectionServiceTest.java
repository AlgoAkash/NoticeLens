package com.noticelens;

import com.noticelens.controller.ReviewedNoticeController;
import com.noticelens.controller.ReviewedNoticeController.Notice;
import com.noticelens.service.NormalizedNoticeProjectionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Transactional
class NormalizedNoticeProjectionServiceTest {
    @Autowired ReviewedNoticeController controller;
    @Autowired NormalizedNoticeProjectionService projection;
    @Autowired JdbcTemplate jdbc;
    @Autowired com.noticelens.service.SourcePdfStore sourcePdfs;

    @Test
    void savingProjectsMultiAudienceDeadlinesAndDeduplicatesPdf() throws Exception {
        String hash = sourcePdfs.save("synthetic projection PDF bytes".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        UUID id = UUID.randomUUID();
        var events = List.of(
            Map.of("kind", "deadline", "subject", "Applications", "date", "2027-01-27", "branch", "ALL", "semester", "3,5"),
            Map.of("kind", "deadline", "subject", "Documents", "date", "2027-01-23", "branch", "ALL", "semester", "3,5"),
            Map.of("kind", "deadline", "subject", "Provisional list", "date", "2027-01-30", "branch", "ALL", "semester", "3,5"));
        var notice = new Notice(id, "Scholarship", "Synthetic", "Test text", List.of(), events,
            List.of(), "SCHOLARSHIP-TEST", hash, List.of());
        controller.save(notice);
        assertEquals(6, count(id, "ACTIVE")); // Three events, each for semesters 3 and 5.
        var duplicate = new Notice(UUID.randomUUID(), "Copy", "Synthetic", "Test text", List.of(),
            events, List.of(), "SCHOLARSHIP-TEST", hash, List.of());
        assertEquals(id, controller.save(duplicate).id());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM reviewed_notice WHERE id = ?",
            Integer.class, duplicate.id()));
    }

    private Map<String, String> exam(String code, String date) {
        return Map.of("kind", "exam", "subject", "Test " + code,
            "branch", "CSIT", "semester", "5", "paperCode", code,
            "examType", "REGULAR", "category", "Exam", "date", date,
            "startTime", "09:30", "endTime", "12:30");
    }

    private void save(UUID id, List<Map<String, String>> events) throws Exception {
        controller.save(new Notice(id, "Test schedule", "Synthetic fixture",
            "Synthetic text", List.of(), events, List.of(), "TEST-SERIES"));
    }

    private int count(UUID id, String status) {
        return jdbc.queryForObject("""
            SELECT count(*) FROM deadlines d JOIN notices n ON d.notice_id = n.id
            WHERE n.reviewed_notice_id = ? AND d.status = ?
            """, Integer.class, id, status);
    }

    @Test
    void projectsRevisionsWithoutDuplicates() throws Exception {
        UUID id = UUID.randomUUID();
        var a = exam("TEST101", "2027-03-15");
        var b = exam("TEST102", "2027-03-15");
        save(id, List.of(a, b));
        assertEquals(2, projection.project(id).projected());
        projection.project(id);
        assertEquals(2, count(id, "ACTIVE"));

        save(id, List.of(exam("TEST101", "2027-03-16"), b));
        projection.project(id);
        projection.project(id);
        assertEquals(2, count(id, "ACTIVE"));
        assertEquals(2, count(id, "SUPERSEDED"));
        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM notice_revisions r
            JOIN deadlines d ON d.id = r.old_deadline_id
            JOIN notices n ON n.id = d.notice_id
            WHERE n.reviewed_notice_id = ?
            """, Integer.class, id));
        assertEquals(2, jdbc.queryForObject("""
            SELECT count(*) FROM notices WHERE reviewed_notice_id = ?
                AND published_on IS NULL AND source_sha256 IS NULL
            """, Integer.class, id));
    }

    @Test
    void skipsUncertainEventsAndKeepsNoticeIdentitySeparate() throws Exception {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        var valid = exam("TEST201", "2027-03-20");
        var uncertain = new HashMap<>(exam("TEST202", "2027-03-20"));
        uncertain.put("date", "");
        uncertain.put("reviewIssue", "Missing date");
        save(first, List.of(valid, uncertain));
        save(second, List.of(valid));
        assertEquals(1, projection.project(first).skipped());
        assertEquals(1, count(first, "ACTIVE"));
        assertEquals(1, projection.project(second).projected());
        assertEquals(1, count(second, "ACTIVE"));
    }
}
