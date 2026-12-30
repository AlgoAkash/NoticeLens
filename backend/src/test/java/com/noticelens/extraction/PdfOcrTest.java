package com.noticelens.extraction;

import com.noticelens.config.PdfProcessingProperties;
import com.noticelens.config.OcrProperties;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

class PdfOcrTest {
  private byte[] scannedPdf() throws IOException {
    try (var doc = new PDDocument(); var bytes = new ByteArrayOutputStream()) {
      var page = new PDPage();
      doc.addPage(page);
      var image = new BufferedImage(400, 100, BufferedImage.TYPE_INT_RGB);
      var graphics = image.createGraphics();
      graphics.setColor(Color.WHITE); graphics.fillRect(0, 0, 400, 100);
      graphics.setColor(Color.BLACK); graphics.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 26));
      graphics.drawString("Exam date: 2027-02-08", 10, 60);
      graphics.dispose();
      try (var stream = new PDPageContentStream(doc, page)) {
        stream.drawImage(LosslessFactory.createFromImage(doc, image), 40, 500, 400, 100);
      }
      doc.save(bytes);
      return bytes.toByteArray();
    }
  }

  @Test void ocrPagesEnterTheSameStructuredExtractionPipeline() throws Exception {
    var fake = new PdfOcrService(OcrProperties.defaults()) {
      @Override public String recognize(PDDocument doc, int index) {
        return "CSIT Sem 5 | BCS501 Database Management System\nExam date: 2027-02-08";
      }
    };
    var document = new PdfTextExtractor(PdfProcessingProperties.defaults(), fake).extract(scannedPdf());
    assertEquals(List.of(1), document.ocrPages());
    var events = new StructuredNoticeEventExtractor().extract(document).events();
    assertEquals(1, events.size());
    assertEquals("2027-02-08", events.get(0).get("date"));
    assertEquals("1", events.get(0).get("sourcePage"));
  }

  @Test void missingEngineProducesAnActionableError() throws Exception {
    var config = new OcrProperties(true, "/nonexistent/noticelens-tesseract", "eng", 100, 2, 2, 1000000);
    var extractor = new PdfTextExtractor(PdfProcessingProperties.defaults(), new PdfOcrService(config));
    var error = assertThrows(PdfOcrService.OcrFailure.class, () -> extractor.extract(scannedPdf()));
    assertTrue(error.getMessage().contains("Tesseract"));
  }

  @Test
  @EnabledOnOs({OS.MAC, OS.LINUX})
  void invokesConfiguredEngineAndReadsItsOutput(@TempDir Path directory) throws Exception {
    Path executable = directory.resolve("test-ocr");
    Files.writeString(executable, "#!/bin/sh\nprintf 'Exam date: 2027-02-08' > \"$2.txt\"\n");
    assertTrue(executable.toFile().setExecutable(true));
    var config = new OcrProperties(true, executable.toString(), "eng", 100, 2, 5, 1000000);
    var result = new PdfTextExtractor(PdfProcessingProperties.defaults(), new PdfOcrService(config)).extract(scannedPdf());
    assertEquals(List.of(1), result.ocrPages());
    assertEquals("Exam date: 2027-02-08", result.text());
  }

  @Test
  @EnabledIfEnvironmentVariable(named = "OCR_INTEGRATION_TEST", matches = "true")
  void recognizesWithInstalledTesseract() throws Exception {
    var result = new PdfTextExtractor().extract(scannedPdf());
    assertEquals(List.of(1), result.ocrPages());
    assertTrue(result.text().contains("2027"), result.text());
  }
}
