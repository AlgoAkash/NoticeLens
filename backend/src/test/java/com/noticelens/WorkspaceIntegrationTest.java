package com.noticelens;

import com.noticelens.controller.ReviewedNoticeController;
import com.noticelens.controller.ReviewedNoticeController.Notice;
import com.noticelens.controller.WorkspaceController;
import com.noticelens.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Transactional
class WorkspaceIntegrationTest {
    @Autowired ReviewedNoticeController notices;
    @Autowired WorkspaceController workspace;
    @Autowired SourcePdfStore pdfs;
    @Autowired DocumentLibraryService library;
    @Autowired JdbcTemplate jdbc;

    private Map<String,String> event(String subject, String kind, String date, String start, String end) {
        var e = new HashMap<String,String>();
        e.put("subject", subject); e.put("kind", kind); e.put("date", date);
        e.put("branch", "CSIT"); e.put("semester", "5");
        e.put("startTime", start); e.put("endTime", end);
        e.put("sourcePage", "2");
        return e;
    }

    private Notice save(UUID id, List<Map<String,String>> events, String hash) throws Exception {
        return notices.save(new Notice(id, "Test notice", "test.pdf", "Test notice text",
            List.of(), events, List.of(), "TEST-" + id, hash, List.of()));
    }

    @Test
    void duplicateExamsDoNotCreateFalseConflictsAndCutoffsRemainVisible() throws Exception {
        var exam = event("Database Management", "exam", "2027-01-08", "09:30", "12:30");
        exam.put("paperCode", "BCS501"); exam.put("examType", "Theory");
        save(UUID.randomUUID(), List.of(exam), null);
        save(UUID.randomUUID(), List.of(exam), null);
        var cutoff = event("Lab submission", "deadline", "2027-01-08", "11:00", "");
        save(UUID.randomUUID(), List.of(cutoff), null);
        var conflicts = workspace.conflicts("CSIT", 5).stream()
            .filter(c -> c.first().start().toLocalDate().equals(LocalDate.parse("2027-01-08"))).toList();
        assertEquals(1, conflicts.size());
        assertEquals("deadline-during-exam", conflicts.getFirst().type());
        assertEquals(0, conflicts.getFirst().overlapMinutes());
        assertTrue(workspace.conflicts("ECE", 5).isEmpty());
    }

    @Test
    void unchangedEventsKeepPdfVersionsAndHistoricalUploadCannotRollBack() throws Exception {
        var dir = Path.of("../docs/NoticeLens_Mixed_Campus_Test_Pack/notices");
        String original = pdfs.save(Files.readAllBytes(dir.resolve("01_placement_original.pdf")));
        String revised = pdfs.save(Files.readAllBytes(dir.resolve("02_placement_revised.pdf")));
        UUID id = UUID.randomUUID();
        var milestone = event("Placement registration", "deadline", "2027-02-01", "11:00", "");
        save(id, List.of(milestone), original);
        save(id, List.of(milestone), revised);
        assertEquals(2, library.history(id).size());
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM notice_revision WHERE notice_id = ?", Integer.class, id));
        var historical = save(UUID.randomUUID(), List.of(milestone), original);
        assertEquals(id, historical.id());
        assertEquals(revised, historical.sourcePdfId());
        assertEquals(revised, save(id, List.of(milestone), original).sourcePdfId());
        assertEquals(2, library.history(id).size());
    }

    @Test
    void searchAndConflictsPreserveMultiDayRangesAndAdjacentSessions() throws Exception {
        var workshop = event("Workshop", "date", "2027-02-03", "10:00", "12:30");
        workshop.put("startDate", "2027-02-02"); workshop.put("category", "Workshop");
        var session = event("Prototype review", "date", "2027-02-03", "11:30", "12:30");
        session.put("category", "Session");
        var adjacent = event("Next session", "date", "2027-02-03", "12:30", "13:00");
        adjacent.put("category", "Session");
        UUID id = UUID.randomUUID();
        save(id, List.of(workshop, session, adjacent), null);
        var found = workspace.events("CSIT", 5, null, null, null,
            LocalDate.parse("2027-02-02"), LocalDate.parse("2027-02-02")).stream()
            .filter(e -> e.noticeId().equals(id)).toList();
        assertEquals(1, found.size());
        assertEquals(LocalDate.parse("2027-02-02"), found.getFirst().startDate());
        var overlaps = workspace.conflicts("CSIT", 5).stream()
            .filter(c -> c.first().noticeId().equals(id) && c.second().noticeId().equals(id)).toList();
        assertEquals(1, overlaps.size());
        assertEquals(60, overlaps.getFirst().overlapMinutes());
    }
}
