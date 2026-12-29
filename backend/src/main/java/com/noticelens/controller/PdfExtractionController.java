package com.noticelens.controller;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import com.noticelens.extraction.AcademicDetailDetector;
import com.noticelens.extraction.AcademicEventDetector;
import com.noticelens.extraction.NoticeDateDetector;
import com.noticelens.extraction.PdfTextExtractor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class PdfExtractionController {
  private final PdfTextExtractor extractor = new PdfTextExtractor();
  private final NoticeDateDetector dateDetector = new NoticeDateDetector();
  private final AcademicDetailDetector academicDetailDetector = new AcademicDetailDetector();

  @PostMapping(path = "/api/notices/extract-pdf", consumes = "multipart/form-data")
  public ResponseEntity<Map<String, Object>> extract(@RequestParam("pdf") MultipartFile pdf) {
    try {
      byte[] bytes = pdf.getBytes();
      if (bytes.length < 5 || !new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")) {
        return ResponseEntity.badRequest().body(Map.of("message", "Choose a valid PDF."));
      }
      String text = extractor.extractText(bytes);
      var dates = dateDetector.detect(text);
      var academicDetails = academicDetailDetector.detect(text);
      return ResponseEntity.ok(Map.of("text", text, "dates", dates, "academicDetails", academicDetails, "academicEvents", new AcademicEventDetector().detect(text)));
    } catch (IOException exception) {
      String message = "Could not extract text from this PDF. Try a smaller PDF with selectable text.";
      return ResponseEntity.unprocessableEntity().body(Map.of("message", message));
    }
  }
}
