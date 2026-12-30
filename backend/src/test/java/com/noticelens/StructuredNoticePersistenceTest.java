package com.noticelens;

import com.noticelens.controller.ReviewedNoticeController;
import com.noticelens.controller.ReviewedNoticeController.Notice;
import com.noticelens.extraction.PdfTextExtractor;
import com.noticelens.extraction.StructuredNoticeEventExtractor;
import com.noticelens.revision.NoticeRevisionStore;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.mock.web.MockMultipartFile;
import com.noticelens.service.SourcePdfStore;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Transactional
class StructuredNoticePersistenceTest {
  @Autowired ReviewedNoticeController controller;
  @Autowired JdbcTemplate jdbc;
  @Autowired ObjectMapper mapper;
  @Autowired SourcePdfStore sourcePdfs;

  @Test void partialScholarshipAmendmentPreservesOtherMilestones() throws Exception {
    var folder = java.nio.file.Path.of("../docs/NoticeLens_Mixed_Campus_Test_Pack/notices");
    org.junit.jupiter.api.Assumptions.assumeTrue(java.nio.file.Files.isDirectory(folder));
    UUID id = UUID.randomUUID();
    for (String file : List.of("03_scholarship_original.pdf", "04_scholarship_addendum.pdf")) {
      var doc = new PdfTextExtractor().extract(java.nio.file.Files.readAllBytes(folder.resolve(file)));
      var extracted = new StructuredNoticeEventExtractor().extract(doc);
      var saved = controller.save(new Notice(id, "Scholarship", "Welfare", doc.text(), List.of(),
          extracted.events(), List.of(), extracted.series()));
      if (file.startsWith("04")) {
        assertEquals(3, saved.events().size());
        assertTrue(saved.events().stream().anyMatch(e -> "2027-01-27".equals(e.get("date"))));
        assertTrue(saved.events().stream().anyMatch(e -> "2027-01-23".equals(e.get("date"))));
        assertTrue(saved.events().stream().anyMatch(e -> "2027-01-30".equals(e.get("date"))));
        assertTrue(saved.unresolvedDates().stream().anyMatch(s -> s.contains("precedes")));
      }
    }
  }

  @Test void attachesOnlyMatchingOriginalPdf() throws Exception {
    byte[] bytes;
    try (var in = getClass().getResourceAsStream("/test-data/05_Mini_Exam_Datesheet_V1_Original.pdf")) {
      assertNotNull(in);
      bytes = in.readAllBytes();
    }
    String text = new PdfTextExtractor().extract(bytes).text();
    UUID id = UUID.randomUUID();
    controller.save(new Notice(id, "PDF source test", "Office", text, List.of(), List.of(), List.of(), ""));
    var file = new MockMultipartFile("pdf", "original.pdf", "application/pdf", bytes);
    String hash = controller.attachSource(id, file).get("sourcePdfId");
    assertArrayEquals(bytes, sourcePdfs.find(hash).get(0));
    String payload = jdbc.queryForObject("SELECT payload::text FROM reviewed_notice WHERE id = ?", String.class, id);
    assertEquals(hash, mapper.readValue(payload, Notice.class).sourcePdfId());
    UUID other = UUID.randomUUID();
    controller.save(notice(other, "", List.of()));
    assertThrows(ResponseStatusException.class, () -> controller.attachSource(other, file));
  }

  private StructuredNoticeEventExtractor.Result fixture(String name) throws Exception {
    try (var in = getClass().getResourceAsStream("/test-data/" + name)) {
      assertNotNull(in);
      return new StructuredNoticeEventExtractor().extract(new PdfTextExtractor().extract(in.readAllBytes()));
    }
  }
  private Notice notice(UUID id, String series, List<Map<String,String>> events) {
    return new Notice(id, "Test schedule", "Synthetic fixture", "Synthetic schedule text", List.of(), events, List.of(), series);
  }
  @Test void persistsAndRevisesAllLargeFixtureEventsWithoutDuplicateRevisions() throws Exception {
    var a = fixture("NoticeLens_Exam_Datesheet_V1_Tentative.pdf");
    var b = fixture("NoticeLens_Exam_Datesheet_V2_Revised.pdf");
    UUID id = UUID.randomUUID();
    var first = controller.save(notice(id, a.series(), a.events()));
    assertEquals(480, first.events().size());
    var second = controller.save(notice(id, b.series(), b.events()));
    assertEquals(480, second.events().size());
    assertEquals(480, second.events().stream().map(e -> e.get("eventKey")).distinct().count());
    assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM notice_revision WHERE notice_id = ?", Integer.class, id));
    var reordered = new ArrayList<>(b.events());
    Collections.reverse(reordered);
    controller.save(notice(id, b.series(), reordered));
    var history = new NoticeRevisionStore(jdbc, mapper).list(id);
    assertEquals(2, history.size());
    assertEquals(480, history.get(0).notice().events().size());
    assertEquals(480, history.get(1).notice().events().size());
    String payload = jdbc.queryForObject("SELECT payload::text FROM reviewed_notice WHERE id = ?", String.class, id);
    assertEquals(480, mapper.readValue(payload, Notice.class).events().size());
  }

  @Test void rejectsExcessiveEventsAndDuplicateConfirmedIdentity() throws Exception {
    var a = fixture("05_Mini_Exam_Datesheet_V1_Original.pdf");
    var oversized = Collections.nCopies(2001, a.events().get(0));
    assertThrows(ResponseStatusException.class, () -> controller.save(notice(UUID.randomUUID(), a.series(), oversized)));
    assertThrows(ResponseStatusException.class, () -> controller.save(notice(UUID.randomUUID(), a.series(),
        List.of(a.events().get(0), a.events().get(0)))));
  }

  @Test void preservesFlaggedEventsWithoutConfirmingThem() throws Exception {
    var result = new StructuredNoticeEventExtractor().extractText("Exam form deadline: 01/02/2027");
    var saved = controller.save(notice(UUID.randomUUID(), result.series(), result.events()));
    assertEquals("", saved.events().get(0).get("date"));
    assertTrue(saved.events().get(0).containsKey("reviewIssue"));
  }
  @Test void acceptsSourcePage150AndRejectsPagesBeyondConfiguredLimit() throws Exception {
    var fixture = fixture("05_Mini_Exam_Datesheet_V1_Original.pdf");
    var event = new LinkedHashMap<>(fixture.events().get(0));
    event.put("sourcePage", "150");
    assertEquals("150", controller.save(notice(UUID.randomUUID(), fixture.series(), List.of(event)))
        .events().get(0).get("sourcePage"));
    event.put("sourcePage", "151");
    assertThrows(ResponseStatusException.class,
        () -> controller.save(notice(UUID.randomUUID(), fixture.series(), List.of(event))));
  }
  @Test void requiresConfirmationForPossibleIdentityReplacement() throws Exception {
    var fixture = fixture("05_Mini_Exam_Datesheet_V1_Original.pdf");
    UUID id = UUID.randomUUID();
    var original = fixture.events().get(0);
    controller.save(notice(id, fixture.series(), List.of(original)));
    var changed = new LinkedHashMap<>(original);
    changed.put("examType", "CARRY OVER");
    assertThrows(RuntimeException.class, () -> controller.save(notice(id, fixture.series(), List.of(changed))));
    changed.put("identityConfirmed", "true");
    var saved = controller.save(notice(id, fixture.series(), List.of(changed)));
    assertFalse(saved.events().get(0).containsKey("identityConfirmed"));
    assertEquals(2, new NoticeRevisionStore(jdbc, mapper).list(id).size());
  }

}
