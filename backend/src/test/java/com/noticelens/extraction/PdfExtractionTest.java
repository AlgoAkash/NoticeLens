package com.noticelens.extraction;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import com.noticelens.config.PdfProcessingProperties;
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
  void accepts150PagesInBatchesAndRejects151() throws IOException {
    var result = extractor.extract(createPagedPdf(150));
    assertEquals(150, result.pages().size());
    assertEquals(150, result.pages().get(149).number());
    assertEquals(List.of("Page 150"), result.pages().get(149).lines());
    var error = assertThrows(PdfTextExtractor.LimitExceeded.class, () -> extractor.extract(createPagedPdf(151)));
    assertEquals("PDF exceeds 150 pages.", error.getMessage());
  }

  @Test
  void configurableBatchSizeAndTextLimitsPreservePageNumbers() throws IOException {
    byte[] pdf = createPagedPdf(7);
    var smallBatches = new PdfTextExtractor(new PdfProcessingProperties(7, 2, 1000));
    var oneBatch = new PdfTextExtractor(new PdfProcessingProperties(7, 20, 1000));
    assertEquals(oneBatch.extract(pdf), smallBatches.extract(pdf));
    assertThrows(PdfTextExtractor.LimitExceeded.class,
        () -> new PdfTextExtractor(new PdfProcessingProperties(6, 2, 1000)).extract(pdf));
    assertThrows(PdfTextExtractor.LimitExceeded.class,
        () -> new PdfTextExtractor(new PdfProcessingProperties(7, 2, 10)).extract(pdf));
    assertThrows(IllegalArgumentException.class, () -> new PdfProcessingProperties(150, 0, 1000));
  }

  @Test
  void structuredExtractionRetainsEventsAcrossAll150Pages() throws IOException {
    var document = extractor.extract(createPagedPdf(150, true));
    var events = new StructuredNoticeEventExtractor().extract(document).events();
    assertEquals(150, events.size());
    assertEquals("150", events.get(149).get("sourcePage"));
    assertEquals("2027-03-01", events.get(149).get("date"));
  }

  private static byte[] createPagedPdf(int pages) throws IOException {
    return createPagedPdf(pages, false);
  }

  private static byte[] createPagedPdf(int pages, boolean structured) throws IOException {
    try (var document = new PDDocument(); var output = new ByteArrayOutputStream()) {
      var font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
      for (int i = 1; i <= pages; i++) {
        var page = new PDPage();
        document.addPage(page);
        try (var content = new PDPageContentStream(document, page)) {
          content.beginText();
          content.setFont(font, 12);
          content.newLineAtOffset(50, 740);
          if (structured) {
            content.showText("CSIT Sem 5 | BCS" + (500 + i) + " Database Systems");
            content.newLineAtOffset(0, -18);
            content.showText("Exam date: 2027-03-01");
          } else content.showText("Page " + i);
          content.endText();
        }
      }
      document.save(output);
      return output.toByteArray();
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
