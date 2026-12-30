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
        byte[] bytes;
        try (var pdf = new org.apache.pdfbox.pdmodel.PDDocument();
             var output = new java.io.ByteArrayOutputStream()) {
            pdf.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            pdf.save(output);
            bytes = output.toByteArray();
        }
        String hash = sourcePdfs.save(bytes);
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

    @Test
    void revisedPlacementReplacesEveryActiveAudience() throws Exception {
        var extractor = new com.noticelens.extraction.StructuredNoticeEventExtractor();
        var pdf = new com.noticelens.extraction.PdfTextExtractor();
        var events = new ArrayList<List<Map<String,String>>>();
        for (String name : List.of("03_placement_original.pdf", "04_placement_revised.pdf")) {
            try (var in = getClass().getResourceAsStream("/test-data/complete-regression/" + name)) {
                assertNotNull(in);
                events.add(extractor.extract(pdf.extract(in.readAllBytes())).events());
            }
        }
        UUID id = UUID.randomUUID();
        save(id, events.getFirst());
        assertEquals(6, count(id, "ACTIVE"));
        save(id, events.getLast());
        projection.project(id);
        projection.project(id);
        assertEquals(12, count(id, "ACTIVE"));
        assertEquals(6, count(id, "SUPERSEDED"));
        var audiences = jdbc.queryForList("""
            SELECT c.branch, count(*) AS total FROM deadlines d
            JOIN notices n ON n.id = d.notice_id
            JOIN student_categories c ON c.id = d.student_category_id
            WHERE n.reviewed_notice_id = ? AND d.status = 'ACTIVE'
            GROUP BY c.branch
            """, id);
        assertEquals(3, audiences.size());
        assertTrue(audiences.stream().allMatch(row -> ((Number) row.get("total")).intValue() == 4));
    }

    @Test
    void projectsMultiDayRangesAndDetectsChangedStartDate() throws Exception {
        UUID id = UUID.randomUUID();
        var range = new HashMap<>(Map.of("kind", "date", "subject", "Exhibit",
            "date", "2027-02-19", "branch", "CSIT", "semester", "5",
            "startTime", "18:00", "endTime", "10:00"));
        range.put("startDate", "2027-02-17");
        save(id, List.of(range));
        assertEquals("2027-02-17", jdbc.queryForObject("""
            SELECT d.start_date::text FROM deadlines d JOIN notices n ON n.id = d.notice_id
            WHERE n.reviewed_notice_id = ? AND d.status = 'ACTIVE'
            """, String.class, id));
        range.put("startDate", "2027-02-18");
        save(id, List.of(range));
        assertEquals(1, count(id, "ACTIVE"));
        assertEquals(1, count(id, "SUPERSEDED"));
    }

}
