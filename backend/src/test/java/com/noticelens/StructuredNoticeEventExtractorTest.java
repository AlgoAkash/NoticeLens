package com.noticelens;

import com.noticelens.extraction.PdfTextExtractor;
import com.noticelens.extraction.StructuredNoticeEventExtractor;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StructuredNoticeEventExtractorTest {
  private final StructuredNoticeEventExtractor extractor = new StructuredNoticeEventExtractor();
  private List<Map<String,String>> fixture(String name) throws Exception {
    try (var stream = getClass().getResourceAsStream("/test-data/" + name)) {
      assertNotNull(stream);
      return extractor.extract(new PdfTextExtractor().extract(stream.readAllBytes())).events();
    }
  }
  private Map<String,Map<String,String>> index(List<Map<String,String>> events) {
    var map = new HashMap<String,Map<String,String>>();
    for (var e : events) assertNull(map.put(e.get("eventKey"), e), "Duplicate key " + e.get("eventKey"));
    return map;
  }
  private Map<String,Integer> compare(List<Map<String,String>> a, List<Map<String,String>> b) {
    var before = index(a); var after = index(b);
    var counts = new HashMap<String,Integer>();
    for (var key : before.keySet()) {
      var x = before.get(key); var y = after.get(key);
      String status;
      if (y == null) status = "removed";
      else {
        boolean date = !Objects.equals(x.get("date"), y.get("date"));
        boolean shift = List.of("startTime","endTime","reportingTime","venue").stream()
            .anyMatch(f -> !Objects.equals(x.get(f), y.get(f)));
        status = date && shift ? "combined" : date ? "date" : shift ? "shift" : "unchanged";
      }
      counts.merge(status, 1, Integer::sum);
    }
    for (var key : after.keySet()) if (!before.containsKey(key)) counts.merge("added", 1, Integer::sum);
    return counts;
  }
  @Test void miniDatesheets() throws Exception {
    var a = fixture("05_Mini_Exam_Datesheet_V1_Original.pdf");
    var b = fixture("05_Mini_Exam_Datesheet_V2_Revised.pdf");
    assertEquals(8, a.size()); assertEquals(8, b.size());
    assertTrue(a.stream().noneMatch(e -> e.containsKey("reviewIssue")), a.toString());
    var counts = compare(a,b);
    assertEquals(4, counts.getOrDefault("unchanged",0), counts.toString());
    assertEquals(4, counts.getOrDefault("date",0) + counts.getOrDefault("shift",0) + counts.getOrDefault("combined",0), counts.toString());
  }
  @Test void largeDatesheets() throws Exception {
    var a = fixture("NoticeLens_Exam_Datesheet_V1_Tentative.pdf");
    var b = fixture("NoticeLens_Exam_Datesheet_V2_Revised.pdf");
    assertEquals(480, a.size()); assertEquals(480, b.size());
    assertTrue(a.stream().noneMatch(e -> e.containsKey("reviewIssue")), a.stream().filter(e -> e.containsKey("reviewIssue")).limit(5).toList().toString());
    assertEquals(Map.of("date",12,"shift",5,"combined",3,"added",3,"removed",3,"unchanged",457), compare(a,b));
  }
  @Test void pageLocalAndAmbiguousDates() {
    var result = extractor.extractText("Notice ID: TEST\nCSIT Sem 5 | BCS501 Database Systems\fMonday, March 01, 2027 | 9:30 AM - 12:30 PM");
    assertEquals("", result.events().get(0).get("date"));
    assertEquals("Missing date", result.events().get(0).get("reviewIssue"));
    var ambiguous = extractor.extractText("Exam form last date: 01/02/2027").events().get(0);
    assertEquals("", ambiguous.get("date")); assertNotNull(ambiguous.get("reviewIssue"));
    var explicit = extractor.extractText("Date format DD/MM/YYYY\nExam form last date: 01/02/2027").events().get(0);
    assertEquals("2027-02-01", explicit.get("date"));
    var invalid = extractor.extractText("Exam form last date: 31/02/2027").events().get(0);
    assertEquals("", invalid.get("date")); assertNotNull(invalid.get("reviewIssue"));
  }
  @Test void reorderedRowsAndRepeatedCodes() {
    String a = "CSIT Sem 5 | BCS501 DBMS\nMonday, March 01, 2027 | 9:30 AM - 12:30 PM\nCSE Sem 5 | BCS501 DBMS\nMonday, March 01, 2027 | 2:00 PM - 5:00 PM";
    String b = "CSE Sem 5 | BCS501 DBMS\nMonday, March 01, 2027 | 2:00 PM - 5:00 PM\nCSIT Sem 5 | BCS501 DBMS\nMonday, March 01, 2027 | 9:30 AM - 12:30 PM";
    var x = extractor.extractText(a).events(); var y = extractor.extractText(b).events();
    assertEquals(2,x.size()); assertEquals(Map.of("unchanged",2),compare(x,y));
  }
  @Test void labelledFixturesMatchExpectedResults() throws Exception {
    var root = Path.of(getClass().getResource("/test-data/Expected_Results.csv").toURI()).getParent();
    var rows = Files.readAllLines(root.resolve("Expected_Results.csv"));
    for (String row : rows.subList(1, rows.size())) {
      String[] expected = row.split(",", -1);
      var events = extractor.extractText(Files.readString(root.resolve("notices").resolve(expected[0]))).events();
      assertEquals(Integer.parseInt(expected[1]), events.size(), expected[0]);
      assertTrue(events.stream().allMatch(e -> expected[2].equals(e.get("kind"))), expected[0]);
      assertTrue(events.stream().allMatch(e -> expected[3].equals(e.get("date"))), expected[0]);
      assertEquals(Long.parseLong(expected[4]), events.stream().filter(e -> e.containsKey("reviewIssue")).count(), expected[0]);
    }
  }
  @Test void rejectsContradictoryWeekdayAndDoesNotAttachDistantDates() {
    var events = extractor.extractText("CSIT Sem 5 | BCS501 DBMS\nUnrelated paragraph\nMonday, March 01, 2027").events();
    assertEquals("", events.get(0).get("date"));
    assertEquals("Missing date", events.get(0).get("reviewIssue"));
    var mismatch = extractor.extractText("CSIT Sem 5 | BCS501 DBMS\nTuesday, March 01, 2027").events();
    assertEquals("Weekday contradicts date", mismatch.get(0).get("reviewIssue"));
  }

  @Test void associatesAdjacentLabelsInEitherOrder() {
    var events = extractor.extractText("""
        Notice ID: TEST
        Semester: 5
        Branch: CSIT
        Paper code: BCS501
        Subject: Database Systems
        Exam date: 2027-03-01
        Subject: Operating Systems
        Paper code: BCS502
        Date: 2027-03-01
        """).events();
    assertEquals(2, events.size());
    assertEquals("Database Systems", events.get(0).get("subject"));
    assertEquals("BCS501", events.get(0).get("paperCode"));
    assertEquals("CSIT", events.get(0).get("branch"));
    assertEquals("5", events.get(0).get("semester"));
    assertTrue(events.get(0).get("evidence").contains("Subject: Database Systems"));
    assertTrue(events.get(0).get("evidence").contains("Paper code: BCS501"));
    assertEquals("Operating Systems", events.get(1).get("subject"));
    assertNotEquals(events.get(0).get("eventKey"), events.get(1).get("eventKey"));
    assertTrue(events.stream().noneMatch(e -> e.containsKey("reviewIssue")));
  }

  @Test void usesRowBranchAndDoesNotReuseDistantLabels() {
    var rows = extractor.extractText("""
        Branch: CSIT
        Semester: 5
        2027-03-01 BCS501 Database Systems THEORY 5 CSE
        """).events();
    assertEquals("CSE", rows.get(0).get("branch"));
    var events = extractor.extractText("""
        Branch: CSIT
        Semester: 5
        Subject: Database Systems
        Paper code: BCS501
        General instructions for candidates
        Exam date: 2027-03-01
        """).events();
    assertEquals("Exam", events.get(0).get("subject"));
    assertEquals("", events.get(0).get("paperCode"));
    assertEquals("Missing exam identity", events.get(0).get("reviewIssue"));
  }

  @Test void associatesPaperLinesWithSectionHeaders() {
    var events = extractor.extractText("""
        Notice ID: TEST
        Semester: 5
        Branch: CSIT
        BCS501 Database Systems
        Exam date: 2027-03-01
        Semester: 6
        Branch: CSE
        BCS501 Database Systems
        Exam date: 2027-03-01
        """).events();
    assertEquals(2, events.size());
    assertEquals("CSIT", events.get(0).get("branch"));
    assertEquals("5", events.get(0).get("semester"));
    assertEquals("CSE", events.get(1).get("branch"));
    assertEquals("6", events.get(1).get("semester"));
    assertEquals(events.get(0).get("date"), events.get(1).get("date"));
    assertNotEquals(events.get(0).get("eventKey"), events.get(1).get("eventKey"));
    assertTrue(events.stream().noneMatch(e -> e.containsKey("reviewIssue")));
  }

}
