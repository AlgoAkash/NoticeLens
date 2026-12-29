package com.noticelens.extraction;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PdfExtractionTest {
  private final PdfTextExtractor extractor = new PdfTextExtractor();
  private final NoticeDateDetector dates = new NoticeDateDetector();
  private final AcademicDetailDetector academics = new AcademicDetailDetector();

  @Test
  void extractsNoticeTextAndStructuredDetails() throws IOException {
    byte[] pdf = createPdf(List.of(
        "Course: CS305 - Database Systems",
        "Semester: 5",
        "Department: Computer Science",
        "Published: January 10, 2027",
        "Deadline: 15 January 2027"
    ));
    String text = extractor.extractText(pdf);
    assertTrue(text.contains("CS305 - Database Systems"));
    assertEquals(List.of(
        new AcademicDetailDetector.AcademicDetail("Course", "CS305 - Database Systems"),
        new AcademicDetailDetector.AcademicDetail("Semester", "5"),
        new AcademicDetailDetector.AcademicDetail("Department", "Computer Science")
    ), academics.detect(text));
    assertEquals(List.of(
        new NoticeDateDetector.DetectedDate("2027-01-10", false),
        new NoticeDateDetector.DetectedDate("2027-01-15", true)
    ), dates.detect(text));
  }

  @Test
  void doesNotGuessAmbiguousOrInvalidDates() {
    var result = dates.detect("Deadline: 01/02/2027. Invalid: 2027-02-30. Published: 2027-01-10.");
    assertEquals(List.of(new NoticeDateDetector.DetectedDate("2027-01-10", false)), result);
    assertFalse(result.get(0).deadline());
  }

  @Test
  void rejectsInvalidAndTextlessPdfs() throws IOException {
    assertThrows(IOException.class, () -> extractor.extractText(new byte[] {1, 2, 3}));
    byte[] blank = createPdf(List.of());
    assertThrows(IOException.class, () -> extractor.extractText(blank));
  }

  @Test
  void rejectsMoreThanFiftyPages() throws IOException {
    try (var document = new PDDocument(); var output = new ByteArrayOutputStream()) {
      for (int i = 0; i < 51; i++) document.addPage(new PDPage());
      document.save(output);
      byte[] pdf = output.toByteArray();
      assertThrows(IOException.class, () -> extractor.extractText(pdf));
    }
  }

  private static byte[] createPdf(List<String> lines) throws IOException {
    try (var document = new PDDocument(); var output = new ByteArrayOutputStream()) {
      var page = new PDPage();
      document.addPage(page);
      if (!lines.isEmpty()) {
        try (var content = new PDPageContentStream(document, page)) {
          content.beginText();
          content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
          content.newLineAtOffset(50, 740);
          for (String line : lines) {
            content.showText(line);
            content.newLineAtOffset(0, -18);
          }
          content.endText();
        }
      }
      document.save(output);
      return output.toByteArray();
    }
  }
}
