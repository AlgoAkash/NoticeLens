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
import com.noticelens.config.PdfProcessingProperties;

@RestController
@RequestMapping("/api/reviewed-notices")
public class ReviewedNoticeController {
  private final JdbcTemplate jdbc;
  private final ObjectMapper mapper;
  private final NoticeRevisionStore revisions;
  private final PdfProcessingProperties pdfLimits;

  public ReviewedNoticeController(JdbcTemplate jdbc, ObjectMapper mapper, PdfProcessingProperties pdfLimits) {
    this.jdbc = jdbc;
    this.mapper = mapper;
    this.pdfLimits = pdfLimits;
    this.revisions = new NoticeRevisionStore(jdbc, mapper);
  }

  public record Notice(UUID id, String title, String source, String text,
      List<Map<String, String>> details, List<Map<String, String>> events,
      List<String> unresolvedDates, String series) {}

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

  private static String get(Map<String,String> e, String field) {
    return e.getOrDefault(field, "").strip();
  }

  @Transactional
  @PostMapping
  public Notice save(@RequestBody Notice notice) throws Exception {
    if (notice.id() == null || notice.title() == null || notice.title().isBlank() || notice.title().length() > 300
        || notice.source() == null || notice.source().isBlank() || notice.source().length() > 300
        || notice.text() == null || notice.text().length() > pdfLimits.maxTextCharacters() || notice.details() == null
        || notice.events() == null || notice.unresolvedDates() == null) invalid("Invalid notice.");
    if (notice.events().size() > StructuredNoticeEventExtractor.MAX_EVENTS || notice.details().size() > 20
        || notice.unresolvedDates().size() > 2000) invalid("Notice exceeds the event or field limit.");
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
      for (var field : e.entrySet()) {
        if (field.getKey() == null || field.getValue() == null || field.getKey().length() > 40
            || field.getValue().length() > 4000) invalid("Invalid event field.");
      }
      String kind = get(e, "kind");
      if (!Set.of("date", "deadline", "exam").contains(kind)) invalid("Invalid event kind.");
      boolean complete = !get(e, "subject").isEmpty() && (!kind.equals("exam") ||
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
      if (!get(e, "startTime").isEmpty() && !get(e, "endTime").isEmpty()
          && get(e, "startTime").compareTo(get(e, "endTime")) >= 0) invalid("Invalid time range.");
      if (!get(e, "sourcePage").isEmpty()) {
        try { int page = Integer.parseInt(get(e, "sourcePage")); if (page < 1 || page > pdfLimits.maxPages()) invalid("Invalid source page."); }
        catch (NumberFormatException ex) { invalid("Invalid source page."); }
      }
      if (!complete && get(e, "reviewIssue").isEmpty()) e.put("reviewIssue", "Missing event identity");
      String key = StructuredNoticeEventExtractor.key(scope, kind, get(e,"branch"), get(e,"semester"),
          get(e,"paperCode"), get(e,"examType"), get(e,"action").isEmpty() ? get(e,"subject") : get(e,"action"));
      // Incomplete records have no reliable identity and must not be matched.
      if (!complete || !get(e, "reviewIssue").isEmpty()) key = "review|" + notice.id() + "|" + index;
      index++;
      if ("true".equals(e.remove("identityConfirmed"))) confirmedKeys.add(key);
      e.put("eventKey", key);
      if (!keys.add(key)) invalid("Duplicate event identity: " + key + ". Review the conflicting records.");
      events.add(e);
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
    Notice normalized = new Notice(notice.id(), notice.title(), notice.source(), notice.text(),
        notice.details(), events, notice.unresolvedDates(), series);
    String payload = mapper.writeValueAsString(normalized);
    jdbc.update("INSERT INTO reviewed_notice (id, payload) VALUES (?, CAST(? AS jsonb)) ON CONFLICT (id) DO UPDATE SET payload = EXCLUDED.payload", notice.id(), payload);
    revisions.appendIfChanged(notice.id(), payload);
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
      notices.add(new Notice(n.id(), n.title(), n.source(), n.text(), n.details(), events, n.unresolvedDates(), n.series()));
    }
    return notices;
  }
}
