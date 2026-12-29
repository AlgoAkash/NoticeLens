package com.noticelens.controller;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import com.noticelens.revision.NoticeRevisionStore;
import com.noticelens.extraction.AcademicEventDetector;
@RestController
@RequestMapping("/api/reviewed-notices")
public class ReviewedNoticeController {
  private final JdbcTemplate jdbc;
  private final ObjectMapper mapper;
  private final NoticeRevisionStore revisions;
  public ReviewedNoticeController(JdbcTemplate jdbc, ObjectMapper mapper) {
    this.jdbc = jdbc;
    this.mapper = mapper;
    this.revisions = new NoticeRevisionStore(jdbc, mapper);
  }
  public record Notice(UUID id, String title, String source, String text, List<Map<String, String>> details, List<Map<String, String>> events, List<String> unresolvedDates) {}
  @org.springframework.transaction.annotation.Transactional
  @PostMapping
  public Notice save(@RequestBody Notice notice) throws Exception {
    if (notice.id() == null || notice.title() == null || notice.title().isBlank() || notice.title().length() > 300 || notice.source() == null || notice.source().isBlank() || notice.source().length() > 300 || notice.text() == null || notice.text().length() > 200000 || notice.details() == null || notice.events() == null || notice.unresolvedDates() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid notice.");
    if (notice.events().size() > 2000 || notice.details().size() > 20) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Too many fields.");
    for (var event : notice.events()) {
      try {
        LocalDate.parse(event.get("date"));
        if (!Set.of("date", "deadline", "exam").contains(event.get("kind"))) throw new IllegalArgumentException();
      } catch (RuntimeException exception) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid event.");
      }
    }
    jdbc.update("INSERT INTO reviewed_notice (id, payload) VALUES (?, CAST(? AS jsonb)) ON CONFLICT (id) DO UPDATE SET payload = EXCLUDED.payload", notice.id(), mapper.writeValueAsString(notice));
    revisions.appendIfChanged(notice.id(), mapper.writeValueAsString(notice));
    return notice;
  }
  // Enrich legacy date-only records for display without changing saved reviews or history.
  private Notice withExtractedSubjects(Notice notice) {
    var extracted = new AcademicEventDetector().detect(notice.text());
    if (extracted.isEmpty()) return notice;
    var events = new ArrayList<Map<String, String>>();
    for (var event : notice.events()) {
      if (event.getOrDefault("subject", "").isBlank()) {
        var matches = extracted.stream().filter(e -> e.get("date").equals(event.get("date"))
            && e.get("kind").equals(event.get("kind"))).toList();
        if (!matches.isEmpty()) {
          for (var match : matches) {
            var enriched = new java.util.LinkedHashMap<>(match);
            enriched.putAll(event);
            events.add(enriched);
          }
          continue;
        }
      }
      events.add(event);
    }
    return new Notice(notice.id(), notice.title(), notice.source(), notice.text(), notice.details(), events, notice.unresolvedDates());
  }
  @GetMapping
  public List<Notice> list() throws Exception {
    var notices = new ArrayList<Notice>();
    for (String payload : jdbc.queryForList("SELECT payload::text FROM reviewed_notice ORDER BY created_at DESC", String.class)) {
      notices.add(withExtractedSubjects(mapper.readValue(payload, Notice.class)));
    }
    return notices;
  }
}
