package com.noticelens.extraction;

import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TrackerNoticeExtractorTest {
  private StructuredNoticeEventExtractor.Result extract() throws Exception {
    var path = Path.of("src/test/resources/test-data/Akash_Kumar_Hackathon_Tracker.pdf");
    var doc = new PdfTextExtractor().extract(Files.readAllBytes(path));
    return new StructuredNoticeEventExtractor().extract(doc);
  }
  private Map<String,String> find(List<Map<String,String>> events, String subject) {
    return events.stream().filter(e -> subject.equals(e.get("subject"))).findFirst()
        .orElseThrow(() -> new AssertionError("Missing " + subject));
  }
  @Test void snapshotEvents() throws Exception {
    var result = extract();
    var events = result.events();
    var meet = find(events, "MeetAndHack Hackathon · R1");
    assertEquals("2026-12-30", meet.get("date"));
    assertEquals("18:00", meet.get("endTime"));
    var open = find(events, "OpenVerse '26 · R2");
    assertEquals("2026-12-27", open.get("startDate"));
    assertEquals("2026-12-29", open.get("date"));
    assertEquals("23:59", open.get("endTime"));
    assertEquals("2027-01-02", find(events, "India AI Fest 2027 · Registration closes").get("date"));
    assertEquals("2027-01-08", find(events, "DBMS").get("date"));
    assertEquals("2027-02-10", find(events, "Open Terminal Season 1 · Profile review").get("date"));
    assertEquals("2027-02-25", find(events, "Open Terminal Season 1 · Prototype submission").get("date"));
    var build = find(events, "HackerRank Orchestrate · Build and submission");
    assertEquals("2027-02-06", build.get("startDate"));
    assertEquals("2027-02-07", build.get("date"));
    assertEquals("18:00", build.get("endTime"));
    assertTrue(events.stream().anyMatch(e -> e.containsKey("reviewIssue")));
    assertEquals(events.size(), events.stream().map(e -> e.get("eventKey")).distinct().count());
  }

  @Test void uncertainSchedulesAreNotConfirmed() throws Exception {
    var events = extract().events();
    assertEquals("Conflicting source schedules",
        find(events, "MeetAndHack Hackathon · R3").get("reviewIssue"));
    assertTrue(events.stream().anyMatch(e -> "Conditional round".equals(e.get("reviewIssue"))));
    assertTrue(events.stream().anyMatch(e -> "Date not confirmed".equals(e.get("reviewIssue"))));
    var registration = find(events, "India AI Fest 2027 · Registration closes");
    assertEquals("Registration", registration.get("category"));
    assertEquals("23:59", registration.get("startTime"));
    assertFalse(registration.containsKey("reviewIssue"));
  }
}
