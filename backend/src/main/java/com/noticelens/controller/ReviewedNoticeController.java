package com.noticelens.controller;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import com.noticelens.revision.NoticeRevisionStore;
import com.noticelens.extraction.StructuredNoticeEventExtractor;
import com.noticelens.extraction.EventClassification;
import com.noticelens.config.PdfProcessingProperties;
import com.noticelens.extraction.PdfTextExtractor;
import com.noticelens.service.SourcePdfStore;
import com.noticelens.service.NormalizedNoticeProjectionService;
import com.noticelens.service.DocumentLibraryService;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/reviewed-notices")
public class ReviewedNoticeController {
  private final JdbcTemplate jdbc;
  private final ObjectMapper mapper;
  private final NoticeRevisionStore revisions;
  private final PdfProcessingProperties pdfLimits;
  private final PdfTextExtractor pdfExtractor;
  private final SourcePdfStore sourcePdfs;
  private final NormalizedNoticeProjectionService projection;
  private final DocumentLibraryService library;

  public ReviewedNoticeController(JdbcTemplate jdbc, ObjectMapper mapper, PdfProcessingProperties pdfLimits,
      PdfTextExtractor pdfExtractor, SourcePdfStore sourcePdfs, NormalizedNoticeProjectionService projection,
      DocumentLibraryService library) {
    this.jdbc = jdbc;
    this.mapper = mapper;
    this.pdfLimits = pdfLimits;
    this.pdfExtractor = pdfExtractor;
    this.sourcePdfs = sourcePdfs;
    this.projection = projection;
    this.library = library;
    this.revisions = new NoticeRevisionStore(jdbc, mapper);
  }

  public record Notice(UUID id, String title, String source, String text,
      List<Map<String, String>> details, List<Map<String, String>> events,
      List<String> unresolvedDates, String series, String sourcePdfId, List<Integer> ocrPages) {
    public Notice(UUID id, String title, String source, String text,
        List<Map<String, String>> details, List<Map<String, String>> events,
        List<String> unresolvedDates, String series) {
      this(id, title, source, text, details, events, unresolvedDates, series, null, List.of());
    }
  }

  private static class IdentityReviewRequired extends RuntimeException {
    IdentityReviewRequired(String message) { super(message); }
  }
  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<Map<String,String>> invalidNotice(ResponseStatusException exception) {
    return ResponseEntity.status(exception.getStatusCode()).body(Map.of("message",
        exception.getReason() == null ? "Invalid notice." : exception.getReason()));
  }
  @ExceptionHandler(IdentityReviewRequired.class)
  public ResponseEntity<Map<String,String>> identityReview(IdentityReviewRequired exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", exception.getMessage()));
  }

  private static String paperIdentity(Map<String,String> event) {
    if (!"exam".equals(get(event, "kind")) || get(event, "branch").isEmpty()
        || get(event, "semester").isEmpty() || get(event, "paperCode").isEmpty()) return "";
    return (get(event, "branch") + "|" + get(event, "semester") + "|" + get(event, "paperCode"))
        .toUpperCase(java.util.Locale.ROOT);
  }

  private static void invalid(String message) {
    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }

  private static String normalizedText(String text) {
    return text == null ? "" : text.replaceAll("\\s+", " ").strip();
  }

  @Transactional
  @PostMapping(path = "/{id}/source-pdf", consumes = "multipart/form-data")
  public Map<String,String> attachSource(@PathVariable UUID id, @RequestParam("pdf") MultipartFile pdf) throws Exception {
    var rows = jdbc.queryForList("SELECT payload::text FROM reviewed_notice WHERE id = ?", String.class, id);
    if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Notice not found.");
    Notice notice = mapper.readValue(rows.get(0), Notice.class);
    byte[] bytes = pdf.getBytes();
    if (bytes.length > 10 * 1024 * 1024 || bytes.length < 5 ||
        !new String(bytes, 0, 5, java.nio.charset.StandardCharsets.US_ASCII).equals("%PDF-"))
      invalid("Choose a valid PDF up to 10 MB.");
    String extracted;
    try { extracted = pdfExtractor.extract(bytes).text(); }
    catch (java.io.IOException ex) { invalid("Could not extract this PDF within the configured limits."); return Map.of(); }
    if (normalizedText(extracted).isEmpty() || !normalizedText(extracted).equals(normalizedText(notice.text())))
      invalid("This PDF does not match the saved notice text.");
    String hash = sourcePdfs.save(bytes);
    if (library.duplicateReviewedNotice(id, hash).isPresent())
      throw new ResponseStatusException(HttpStatus.CONFLICT, "This PDF already belongs to a reviewed notice or an older version.");
    var locked = jdbc.queryForList("SELECT payload::text FROM reviewed_notice WHERE id = ? FOR UPDATE", String.class, id);
    if (locked.isEmpty() || !mapper.readValue(locked.getFirst(), Notice.class).equals(notice))
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Notice changed. Reload before attaching the PDF.");
    library.register(id, notice.title(), pdf.getOriginalFilename() == null ? hash + ".pdf" : pdf.getOriginalFilename(), bytes);
    jdbc.update("UPDATE reviewed_notice SET payload = jsonb_set(payload, '{sourcePdfId}', to_jsonb(?::text)) WHERE id = ?", hash, id);
    return Map.of("sourcePdfId", hash);
  }

  private static String get(Map<String,String> e, String field) {
    return e.getOrDefault(field, "").strip();
  }

  @Transactional(rollbackFor = Exception.class)
  @PostMapping
  public Notice save(@RequestBody Notice notice) throws Exception {
    if (notice.id() == null || notice.title() == null || notice.title().isBlank() || notice.title().length() > 300
        || notice.source() == null || notice.source().isBlank() || notice.source().length() > 300
        || notice.text() == null || notice.text().length() > pdfLimits.maxTextCharacters() || notice.details() == null
        || notice.events() == null || notice.unresolvedDates() == null) invalid("Invalid notice.");
    if (notice.events().size() > StructuredNoticeEventExtractor.MAX_EVENTS || notice.details().size() > 20
        || notice.unresolvedDates().size() > 2000) invalid("Notice exceeds the event or field limit.");
    if (notice.sourcePdfId() != null && (!notice.sourcePdfId().matches("[a-f0-9]{64}") ||
        jdbc.queryForObject("SELECT count(*) FROM notice_source_pdf WHERE sha256 = ?", Integer.class, notice.sourcePdfId()) == 0))
      invalid("Source PDF is unavailable. Upload it again.");
    if (notice.sourcePdfId() != null) {
      var duplicate = library.duplicateReviewedNotice(notice.id(), notice.sourcePdfId());
      if (duplicate.isPresent()) {
        var current = jdbc.queryForObject("SELECT payload::text FROM reviewed_notice WHERE id = ?",
            String.class, duplicate.get());
        return mapper.readValue(current, Notice.class);
      }
    }
    var ocrPages = notice.ocrPages() == null ? List.<Integer>of() : notice.ocrPages();
    if (ocrPages.size() > pdfLimits.maxPages() || ocrPages.stream().anyMatch(p -> p == null || p < 1 || p > pdfLimits.maxPages()))
      invalid("Invalid OCR page numbers.");
    String series = notice.series() == null ? "" : notice.series().strip();
    if (series.length() > 160) invalid("Notice series is too long.");
    // Serialize concurrent updates to the same notice before assigning revision numbers.
    var existing = jdbc.queryForList("SELECT payload::text FROM reviewed_notice WHERE id = ? FOR UPDATE", String.class, notice.id());
    Notice oldNotice = existing.isEmpty() ? null : mapper.readValue(existing.get(0), Notice.class);
    if (oldNotice != null) {
      Notice old = oldNotice;
      if (old.series() != null && !old.series().isBlank()) {
        if (!series.isEmpty() && !old.series().equalsIgnoreCase(series)) invalid("Notice series differs from the original.");
        series = old.series();
      }
    }
    String scope = series.isEmpty() ? notice.id().toString() : series;
    var events = new ArrayList<Map<String,String>>();
    var keys = new HashSet<String>();
    var confirmedKeys = new HashSet<String>();
    int index = 0;
    for (var input : notice.events()) {
      if (input == null || input.size() > 24) invalid("Invalid event fields.");
      var e = new LinkedHashMap<>(input);
      e.remove("sourcePdfId");
      if (notice.sourcePdfId() != null) e.put("sourcePdfId", notice.sourcePdfId());
      for (var field : e.entrySet()) {
        if (field.getKey() == null || field.getValue() == null || field.getKey().length() > 40
            || field.getValue().length() > 4000) invalid("Invalid event field.");
      }
      String kind = get(e, "kind");
      if (oldNotice != null && !series.isEmpty() && series.equalsIgnoreCase(oldNotice.series())
          && notice.text().matches("(?is).*\\bonly the .{1,90}(?:cutoff|deadline) is extended from .+")
          && get(e, "branch").isEmpty()) {
        var candidates = oldNotice.events().stream().filter(old ->
            get(old, "action").equalsIgnoreCase(get(e, "action"))).toList();
        if (candidates.size() == 1) {
          var old = candidates.get(0);
          for (String field : List.of("branch", "semester", "eligibility", "action", "subject"))
            if (old.containsKey(field)) e.put(field, old.get(field));
        }
      }
      if (!Set.of("date", "deadline", "exam").contains(kind)) invalid("Invalid event kind.");
      boolean tracker = series.startsWith("TRACKER-");
      boolean complete = !get(e, "subject").isEmpty() && (tracker || !kind.equals("exam") ||
          (!get(e, "paperCode").isEmpty() && !get(e, "branch").isEmpty() &&
           get(e, "semester").matches("[1-8]") && !get(e, "examType").isEmpty()));
      if (!get(e, "date").isEmpty()) {
        try { LocalDate.parse(get(e, "date")); } catch (RuntimeException ex) { invalid("Invalid event date."); }
      } else if (get(e, "reviewIssue").isEmpty()) invalid("Missing event date must be flagged for review.");
      for (String field : List.of("startTime", "endTime", "reportingTime")) {
        if (!get(e, field).isEmpty()) {
          try { LocalTime.parse(get(e, field)); } catch (RuntimeException ex) { invalid("Invalid " + field + "."); }
        }
      }
      if (!get(e, "startDate").isEmpty()) {
        try {
          if (LocalDate.parse(get(e, "startDate")).isAfter(LocalDate.parse(get(e, "date"))))
            invalid("Invalid event date range.");
        } catch (java.time.format.DateTimeParseException ex) { invalid("Invalid event date range."); }
      }
      if (get(e, "startDate").isEmpty() && !get(e, "startTime").isEmpty() && !get(e, "endTime").isEmpty()
          && get(e, "startTime").compareTo(get(e, "endTime")) >= 0) invalid("Invalid time range.");
      if (!get(e, "sourcePage").isEmpty()) {
        try { int page = Integer.parseInt(get(e, "sourcePage")); if (page < 1 || page > pdfLimits.maxPages()) invalid("Invalid source page."); }
        catch (NumberFormatException ex) { invalid("Invalid source page."); }
      }
      if (!complete && get(e, "reviewIssue").isEmpty()) e.put("reviewIssue", "Missing event identity");
      String key = StructuredNoticeEventExtractor.key(scope, kind, get(e,"branch"), get(e,"semester"),
          get(e,"paperCode"), get(e,"examType"), get(e,"action").isEmpty() ? get(e,"subject") : get(e,"action"));
      if (tracker && !get(e, "action").isEmpty())
        key = scope + "|tracker|" + get(e, "action").toUpperCase(java.util.Locale.ROOT);
      // Incomplete records have no reliable identity and must not be matched.
      if (!complete || !get(e, "reviewIssue").isEmpty()) key = "review|" + notice.id() + "|" + index;
      index++;
      if ("true".equals(e.remove("identityConfirmed"))) confirmedKeys.add(key);
      e.put("eventKey", key);
      if (!keys.add(key)) invalid("Duplicate event identity: " + key + ". Review the conflicting records.");
      events.add(EventClassification.enrich(e));
    }
    // Only explicitly scoped amendments inherit untouched records. Full revisions
    // continue to replace the schedule. Keep the original PDF for inherited evidence.
    if (oldNotice != null && !series.isEmpty() && series.equalsIgnoreCase(oldNotice.series())
        && notice.text().matches("(?is).*\\bonly the .{1,90}(?:cutoff|deadline) is extended from .+")) {
      if (events.size() != 1 || !get(events.get(0), "reviewIssue").isEmpty())
        invalid("Review the partial amendment before saving.");
      boolean matched = oldNotice.events().stream().anyMatch(e -> get(e, "eventKey").equals(get(events.get(0), "eventKey")));
      if (!matched) invalid("The amended milestone could not be matched to the original notice.");
      for (var old : oldNotice.events()) {
        String key = get(old, "eventKey");
        if (keys.contains(key)) continue;
        var inherited = new LinkedHashMap<>(old);
        if (get(inherited, "sourcePdfId").isEmpty() && oldNotice.sourcePdfId() != null)
          inherited.put("sourcePdfId", oldNotice.sourcePdfId());
        events.add(inherited); keys.add(key);
      }
      if (events.size() > StructuredNoticeEventExtractor.MAX_EVENTS) invalid("Notice exceeds the event limit.");
    }
    if (oldNotice != null) {
      var oldKeys = new HashSet<String>();
      for (var old : oldNotice.events()) oldKeys.add(get(old, "eventKey"));
      var removed = oldNotice.events().stream().filter(e -> !keys.contains(get(e, "eventKey"))
          && get(e, "reviewIssue").isEmpty()).toList();
      for (var event : events) {
        String key = get(event, "eventKey"), paper = paperIdentity(event);
        if (paper.isEmpty() || oldKeys.contains(key) || confirmedKeys.contains(key)) continue;
        boolean possible = removed.stream().anyMatch(old -> paper.equals(paperIdentity(old)));
        if (possible) throw new IdentityReviewRequired("Possible identity change for " + get(event, "subject")
            + " (" + get(event, "paperCode") + "). Review the exam type and explicitly confirm the identity change before saving.");
      }
    }
    var unresolved = new ArrayList<>(notice.unresolvedDates());
    if (oldNotice != null && notice.text().matches("(?is).*\\bonly the .{1,90}(?:cutoff|deadline) is extended from .+")) {
      var applications = events.stream().filter(e -> get(e, "action").toLowerCase(java.util.Locale.ROOT).contains("application")
          && !get(e, "date").isEmpty()).findFirst();
      var submission = events.stream().filter(e -> get(e, "action").toLowerCase(java.util.Locale.ROOT).contains("document submission")
          && !get(e, "date").isEmpty()).findFirst();
      if (applications.isPresent() && submission.isPresent() &&
          get(submission.get(), "date").compareTo(get(applications.get(), "date")) < 0)
        unresolved.add("Document submission precedes the revised application cutoff. Verify the schedule.");
    }
    Notice normalized = new Notice(notice.id(), notice.title(), notice.source(), notice.text(),
        notice.details(), events, unresolved, series, notice.sourcePdfId(), ocrPages);
    String payload = mapper.writeValueAsString(normalized);
    jdbc.update("INSERT INTO reviewed_notice (id, payload) VALUES (?, CAST(? AS jsonb)) ON CONFLICT (id) DO UPDATE SET payload = EXCLUDED.payload", notice.id(), payload);
    revisions.appendIfChanged(notice.id(), payload);
    projection.project(notice.id());
    if (notice.sourcePdfId() != null) {
      byte[] pdf = sourcePdfs.find(notice.sourcePdfId()).getFirst();
      String filename = notice.source().toLowerCase(java.util.Locale.ROOT).endsWith(".pdf")
          && notice.source().length() <= 255 ? notice.source() : notice.sourcePdfId() + ".pdf";
      library.register(notice.id(), notice.title(), filename, pdf);
    }
    return normalized;
  }

  @GetMapping
  public List<Notice> list() throws Exception {
    var notices = new ArrayList<Notice>();
    for (String payload : jdbc.queryForList("SELECT payload::text FROM reviewed_notice ORDER BY created_at DESC", String.class)) {
      // Old payloads remain readable. Their date-only events cannot be safely matched.
      Notice n = mapper.readValue(payload, Notice.class);
      var events = new ArrayList<Map<String,String>>();
      int index = 0;
      for (var event : n.events()) {
        var e = new LinkedHashMap<>(event);
        if (get(e, "eventKey").isEmpty()) {
          e.put("eventKey", "legacy|" + n.id() + "|" + index);
          e.put("reviewIssue", "Legacy event requires identity review");
        }
        events.add(e);
        index++;
      }
      notices.add(new Notice(n.id(), n.title(), n.source(), n.text(), n.details(), events, n.unresolvedDates(), n.series(), n.sourcePdfId(), n.ocrPages()));
    }
    return notices;
  }
}
