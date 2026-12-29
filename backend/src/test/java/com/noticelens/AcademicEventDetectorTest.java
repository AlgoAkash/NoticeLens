package com.noticelens;

import com.noticelens.extraction.AcademicEventDetector;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AcademicEventDetectorTest {
  @Test void extractsSeparateSubjectsOnTheSameDate() {
    String text = """
        Branch: CSIT | Course: BT-CSIT
        Monday, February 08, 2027 9.00 AM 9.30 AM - 12.30 PM BCS501 Database Systems REG+COP 5 BT-CSIT
        Monday, February 08, 2027 1.30 PM 2.00 PM - 5.00 PM BCS502 Operating Systems REG+COP 5 BT-CSIT
        """;
    var events = new AcademicEventDetector().detect(text);
    assertEquals(2, events.size());
    assertEquals("Database Systems", events.get(0).get("subject"));
    assertEquals("2027-02-08", events.get(0).get("date"));
    assertEquals("CSIT", events.get(0).get("branch"));
    assertEquals("5", events.get(0).get("semester"));
    assertEquals("Operating Systems", events.get(1).get("subject"));
  }

  @Test void identifiesExplicitFormDeadlines() {
    var events = new AcademicEventDetector().detect("Exam form last date: February 10, 2027");
    assertEquals(1, events.size());
    assertEquals("Exam form", events.get(0).get("category"));
    assertEquals("deadline", events.get(0).get("kind"));
  }

  @Test void avoidsInventingSubjectsForUnlabeledDates() {
    assertTrue(new AcademicEventDetector().detect("Published February 10, 2027").isEmpty());
  }
}
