package com.noticelens.service;

import com.noticelens.controller.ReviewedNoticeController.Notice;
import org.springframework.stereotype.Service;
import java.time.*;
import java.util.*;

@Service
public class StudentEventConflictService {
    public record TimedEvent(UUID noticeId, String eventKey, String subject,
        String kind, String category, LocalDateTime start, LocalDateTime end,
        String sourcePdfId, String sourcePage) {}

    public record Conflict(TimedEvent first, TimedEvent second,
        LocalDateTime overlapStart, LocalDateTime overlapEnd, long overlapMinutes) {}

    public List<Conflict> detect(List<Notice> notices, String branch, int semester) {
        if (branch == null || branch.isBlank() || semester < 1 || semester > 8)
            throw new IllegalArgumentException("Invalid student profile");
        var events = new ArrayList<TimedEvent>();
        var seen = new HashSet<List<Object>>();
        for (Notice notice : notices) {
            for (var event : notice.events()) {
                parse(notice.id(), event, branch, semester).ifPresent(e -> {
                    if (seen.add(List.of(e.noticeId(), e.eventKey()))) events.add(e);
                });
            }
        }
        events.sort(Comparator.comparing(TimedEvent::start)
            .thenComparing(TimedEvent::eventKey));
        var conflicts = new ArrayList<Conflict>();
        for (int i = 0; i < events.size(); i++) {
            var a = events.get(i);
            for (int j = i + 1; j < events.size(); j++) {
                var b = events.get(j);
                if (!b.start().isBefore(a.end())) break;
                var end = a.end().isBefore(b.end()) ? a.end() : b.end();
                long minutes = Duration.between(b.start(), end).toMinutes();
                if (minutes > 0)
                    conflicts.add(new Conflict(a, b, b.start(), end, minutes));
            }
        }
        return List.copyOf(conflicts);
    }

    private Optional<TimedEvent> parse(UUID id, Map<String, String> event,
            String branch, int semester) {
        String key = value(event, "eventKey");
        String subject = value(event, "subject");
        String kind = value(event, "kind");
        String branches = value(event, "branch");
        String semesters = value(event, "semester");
        if (key.isEmpty() || key.startsWith("review|") || key.startsWith("legacy|")
            || subject.isEmpty() || !value(event, "reviewIssue").isEmpty())
            return Optional.empty();
        if (kind.equals("exam") && (branches.isEmpty() || semesters.isEmpty()))
            return Optional.empty();
        if (!matches(branches, branch, true) || !matches(semesters, String.valueOf(semester), false))
            return Optional.empty();
        if (value(event, "eligibility").toLowerCase(Locale.ROOT).matches(".*(existing hostel residents|residents only).*"))
            return Optional.empty();
        try {
            var date = LocalDate.parse(value(event, "date"));
            String startDate = value(event, "startDate");
            var start = LocalDateTime.of(startDate.isEmpty() ? date : LocalDate.parse(startDate),
                LocalTime.parse(value(event, "startTime")));
            var end = LocalDateTime.of(date, LocalTime.parse(value(event, "endTime")));
            if (!start.isBefore(end)) return Optional.empty();
            return Optional.of(new TimedEvent(id, key, subject, kind,
                value(event, "category"), start, end,
                value(event, "sourcePdfId"), value(event, "sourcePage")));
        } catch (DateTimeException ex) {
            return Optional.empty();
        }
    }

    private boolean matches(String values, String target, boolean branch) {
        if (values.isBlank()) return true;
        for (String part : values.split("[,|]")) {
            String normalized = part.strip().toUpperCase(Locale.ROOT);
            if (!branch) normalized = normalized.replaceFirst("^SEM(?:ESTER)?\\s*", "");
            if (normalized.equals("ALL") || normalized.equalsIgnoreCase(target.strip())) return true;
        }
        return false;
    }

    private String value(Map<String,String> event, String key) {
        return Objects.toString(event.get(key), "").strip();
    }
}