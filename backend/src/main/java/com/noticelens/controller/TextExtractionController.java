package com.noticelens.controller;

import java.util.Map;
import com.noticelens.extraction.AcademicDetailDetector;
import com.noticelens.extraction.StructuredNoticeEventExtractor;
import com.noticelens.extraction.EventClassification;
import com.noticelens.extraction.NoticeDateDetector;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TextExtractionController {
  private final NoticeDateDetector dates = new NoticeDateDetector();
  private final AcademicDetailDetector academics = new AcademicDetailDetector();

  public record TextRequest(String text) {}

  @PostMapping("/api/notices/extract-text")
  public ResponseEntity<Map<String, Object>> extract(@RequestBody TextRequest request) {
    if (request.text() == null || request.text().isBlank() || request.text().length() > 20000) {
      return ResponseEntity.badRequest().body(Map.of("message", "Enter notice text up to 20000 characters."));
    }
    String text = request.text().strip();
    StructuredNoticeEventExtractor.Result structured;
    try { structured = new StructuredNoticeEventExtractor().extractText(text); }
    catch (IllegalArgumentException exception) {
      return ResponseEntity.unprocessableEntity().body(Map.of("message", exception.getMessage()));
    }
    return ResponseEntity.ok(Map.of("text", text, "dates", dates.detect(text), "academicDetails", academics.detect(text), "academicEvents", structured.events().stream().map(EventClassification::enrich).toList(), "series", structured.series(), "issues", structured.issues()));
  }
}
