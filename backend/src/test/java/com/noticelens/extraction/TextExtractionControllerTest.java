package com.noticelens.extraction;

import com.noticelens.controller.TextExtractionController;
import com.noticelens.controller.TextExtractionController.TextRequest;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TextExtractionControllerTest {
  private final TextExtractionController controller = new TextExtractionController();

  @Test
  void extractsDatesAndAcademicDetailsFromPastedText() {
    var response = controller.extract(new TextRequest("Course: Database Systems\nSemester: 5\nDeadline: 15 January 2027"));
    assertEquals(200, response.getStatusCode().value());
    var body = response.getBody();
    assertEquals("Course: Database Systems\nSemester: 5\nDeadline: 15 January 2027", body.get("text"));
    assertEquals(2, ((java.util.List<?>) body.get("academicDetails")).size());
    assertEquals(java.util.List.of(new NoticeDateDetector.DetectedDate("2027-01-15", true)), body.get("dates"));
  }

  @Test
  void rejectsEmptyAndOversizedText() {
    assertEquals(400, controller.extract(new TextRequest("  ")).getStatusCode().value());
    assertEquals(400, controller.extract(new TextRequest("x".repeat(20001))).getStatusCode().value());
  }
}
