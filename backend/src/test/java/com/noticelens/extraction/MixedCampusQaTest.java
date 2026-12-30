package com.noticelens.extraction;

import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class MixedCampusQaTest {
  private List<Map<String,String>> events(String prefix) throws Exception {
    var folder = Path.of("../docs/NoticeLens_Mixed_Campus_Test_Pack/notices");
    assumeTrue(Files.isDirectory(folder), "Local QA pack not present");
    try (var files = Files.list(folder)) {
      var file = files.filter(p -> p.getFileName().toString().startsWith(prefix)).findFirst().orElseThrow();
      return new StructuredNoticeEventExtractor().extract(new PdfTextExtractor().extract(Files.readAllBytes(file))).events();
    }
  }

  @Test void generalNoticeRegressions() throws Exception {
    var sports = events("15_");
    assertEquals(3, sports.size());
    assertEquals("2027-02-17", sports.get(2).get("date"));
    var conflict = events("12_");
    assertEquals(2, conflict.size());
    var registration = conflict.stream().filter(e -> e.get("subject").contains("Registration")).findFirst().orElseThrow();
    assertEquals("", registration.get("date"));
    assertTrue(registration.containsKey("reviewIssue"));
    var original = events("07_");
    assertEquals(6, original.size());
    assertEquals(6, original.stream().map(e -> e.get("eventKey")).distinct().count());
    var scholarship = events("03_");
    var amendment = events("04_");
    assertEquals(3, scholarship.size());
    assertEquals(1, amendment.size());
    assertEquals("2027-01-27", amendment.get(0).get("date"));
    assertEquals("SWO/2027/005", amendment.get(0).get("eventKey").split("\\|")[0]);
    assertTrue(events("14_").isEmpty());
    assertEquals(2, events("13_").stream().filter(e -> e.containsKey("reviewIssue")).count());
  }
  @Test
  @EnabledIfEnvironmentVariable(named = "MIXED_QA_DUMP", matches = ".+")
  void dumpActualResults() throws Exception {
    var folder = Path.of("../docs/NoticeLens_Mixed_Campus_Test_Pack/notices");
    var results = new ArrayList<Map<String,Object>>();
    try (var files = Files.list(folder)) {
      for (var file : files.sorted().toList()) {
        if (!file.toString().endsWith(".pdf")) continue;
        var row = new LinkedHashMap<String,Object>();
        row.put("file", file.getFileName().toString());
        try {
          var doc = new PdfTextExtractor().extract(Files.readAllBytes(file));
          var extracted = new StructuredNoticeEventExtractor().extract(doc);
          row.put("text", doc.text()); row.put("ocrPages", doc.ocrPages());
          row.put("series", extracted.series()); row.put("events", extracted.events()); row.put("issues", extracted.issues());
        } catch (Exception ex) { row.put("error", ex.getMessage()); }
        results.add(row);
      }
    }
    Files.writeString(Path.of(System.getenv("MIXED_QA_DUMP")), JsonMapper.builder().build().writeValueAsString(results));
  }
}
