package com.noticelens.extraction;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ContextDateTest {
  @Test void infersOnlyWithinExplicitPeriod() {
    var detector = new NoticeDateDetector();
    var period = detector.period("Schedule period: December 2026–March 2027");
    var matches = detector.matches("30 Dec and 8 Jan and 31 Feb", false, period);
    assertEquals("2026-12-30", matches.get(0).date());
    assertEquals("2027-01-08", matches.get(1).date());
    assertNotNull(matches.get(2).issue());
    var ambiguous = detector.period("December 2026–December 2027");
    assertNotNull(detector.matches("30 Dec", false, ambiguous).getFirst().issue());
    assertTrue(detector.matches("30 Dec", false, null).isEmpty());
    assertEquals(1, detector.matches("30 Dec 2026", false, period).size());
  }

  @Test void extractsDateFirstRowsWithPageLocalAudience() {
    String text = "Schedule period: December 2026–March 2027\nCSIT Semester 5\n18 Feb | Coding workshop";
    var page = new PdfTextExtractor.Page(1, text.lines().toList());
    var result = new GeneralNoticeExtractor().extract(
        new PdfTextExtractor.Document(text, List.of(page)), "TEST");
    assertEquals(1, result.events().size());
    var event = result.events().getFirst();
    assertEquals("Coding workshop", event.get("subject"));
    assertEquals("2027-02-18", event.get("date"));
    assertEquals("CSIT", event.get("branch"));
    assertEquals("5", event.get("semester"));
  }
}
