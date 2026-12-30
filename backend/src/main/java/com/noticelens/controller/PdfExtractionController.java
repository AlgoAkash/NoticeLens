package com.noticelens.controller;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import com.noticelens.extraction.AcademicDetailDetector;
import com.noticelens.extraction.StructuredNoticeEventExtractor;
import com.noticelens.extraction.EventClassification;
import com.noticelens.extraction.NoticeDateDetector;
import com.noticelens.extraction.PdfTextExtractor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import com.noticelens.service.SourcePdfStore;
import java.util.LinkedHashMap;

@RestController
public class PdfExtractionController {
  private final PdfTextExtractor extractor;
  private final SourcePdfStore sourcePdfs;
  private final NoticeDateDetector dateDetector = new NoticeDateDetector();
  private final AcademicDetailDetector academicDetailDetector = new AcademicDetailDetector();

  public PdfExtractionController(PdfTextExtractor extractor, SourcePdfStore sourcePdfs) {
    this.extractor = extractor;
    this.sourcePdfs = sourcePdfs;
  }

  @PostMapping(path = "/api/notices/extract-pdf", consumes = "multipart/form-data")
  public ResponseEntity<Map<String, Object>> extract(@RequestParam("pdf") MultipartFile pdf) {
    try {
      byte[] bytes = pdf.getBytes();
      if (bytes.length < 5 || !new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")) {
        return ResponseEntity.badRequest().body(Map.of("message", "Choose a valid PDF."));
      }
      var document = extractor.extract(bytes);
      String text = document.text();
      var structured = new StructuredNoticeEventExtractor().extract(document);
      var dates = dateDetector.detect(text);
      var academicDetails = academicDetailDetector.detect(text);
      var result = new LinkedHashMap<String, Object>();
      result.put("text", text);
      result.put("dates", dates);
      result.put("academicDetails", academicDetails);
      result.put("academicEvents", structured.events().stream().map(EventClassification::enrich).toList());
      result.put("series", structured.series());
      result.put("issues", structured.issues());
      result.put("ocrPages", document.ocrPages());
      result.put("sourcePdfId", sourcePdfs.save(bytes));
      return ResponseEntity.ok(result);
    } catch (IllegalArgumentException exception) {
      return ResponseEntity.unprocessableEntity().body(Map.of("message", exception.getMessage()));
    } catch (PdfTextExtractor.LimitExceeded exception) {
      return ResponseEntity.unprocessableEntity().body(Map.of("message", exception.getMessage()));
    } catch (com.noticelens.extraction.PdfOcrService.OcrFailure exception) {
      return ResponseEntity.unprocessableEntity().body(Map.of("message", exception.getMessage()));
    } catch (IOException exception) {
      String message = "No selectable PDF text.".equals(exception.getMessage()) ? exception.getMessage()
          : "Could not extract text from this PDF. Try a smaller PDF with selectable text.";
      return ResponseEntity.unprocessableEntity().body(Map.of("message", message));
    }
  }
}
