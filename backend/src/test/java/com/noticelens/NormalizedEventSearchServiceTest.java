package com.noticelens;

import com.noticelens.controller.ReviewedNoticeController;
import com.noticelens.controller.ReviewedNoticeController.Notice;
import com.noticelens.extraction.*;
import com.noticelens.service.NormalizedEventSearchService;
import com.noticelens.service.SourcePdfStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Transactional
class NormalizedEventSearchServiceTest {
    @Autowired ReviewedNoticeController controller;
    @Autowired NormalizedEventSearchService search;
    @Autowired SourcePdfStore sourcePdfs;

    private Notice save(UUID id, String filename) throws Exception {
        var path = Path.of("../docs/NoticeLens_Mixed_Campus_Test_Pack/notices", filename);
        byte[] bytes = Files.readAllBytes(path);
        var doc = new PdfTextExtractor().extract(bytes);
        var extracted = new StructuredNoticeEventExtractor().extract(doc);
        return controller.save(new Notice(id, filename, "QA fixture", doc.text(),
            List.of(), extracted.events(), List.of(), extracted.series(),
            sourcePdfs.save(bytes), doc.ocrPages()));
    }

    private List<NormalizedEventSearchService.Event> events(UUID id,
            String branch, Integer semester) {
        return search.search(branch, semester, null, null, null, null, null)
            .stream().filter(e -> id.equals(e.noticeId())).toList();
    }

    @Test
    void scholarshipEventsAreUniqueForBothSemesters() throws Exception {
        UUID id = UUID.randomUUID();
        var notice = save(id, "03_scholarship_original.pdf");
        assertEquals(3, events(id, null, null).size());
        assertEquals(3, events(id, "CSIT", 3).size());
        assertEquals(3, events(id, "CSE", 5).size());
        assertEquals(0, events(id, "CSIT", 7).size());
        assertTrue(events(id, "CSIT", 3).stream().allMatch(e ->
            notice.sourcePdfId().equals(e.sourcePdfId()) && e.sourcePage() == 1));
    }

    @Test
    void placementMatchesEligibleStudentsWithoutDuplicates() throws Exception {
        UUID id = UUID.randomUUID();
        save(id, "02_placement_revised.pdf");
        assertEquals(4, events(id, null, null).size());
        assertEquals(4, events(id, "CSIT", 7).size());
        assertEquals(4, events(id, "ECE", 7).size());
        assertEquals(0, events(id, "CSIT", 5).size());
    }

    @Test
    void validatesDateRangeAndSemester() {
        assertThrows(IllegalArgumentException.class, () ->
            search.search("CSIT", 9, null, null, null, null, null));
        assertThrows(IllegalArgumentException.class, () ->
            search.search(null, null, null, null, null,
                LocalDate.of(2027, 2, 1), LocalDate.of(2027, 1, 1)));
    }
}
