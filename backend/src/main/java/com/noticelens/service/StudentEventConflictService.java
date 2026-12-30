package com.noticelens.service;

import com.noticelens.controller.ReviewedNoticeController.Notice;
import com.noticelens.extraction.EventClassification;
import org.springframework.stereotype.Service;
import java.time.*;
import java.util.*;

@Service
public class StudentEventConflictService {
    public record TimedEvent(UUID noticeId, String eventKey, String subject,
        String kind, String category, LocalDateTime start, LocalDateTime end,
        String sourcePdfId, String sourcePage) {}

    public record Conflict(TimedEvent first, TimedEvent second,
        LocalDateTime overlapStart, LocalDateTime overlapEnd, long overlapMinutes, String type) {}

    // The caller supplies the current reviewed notices, never revision snapshots.
    public List<Conflict> detect(List<Notice> notices, String branch, int semester) {
        if (branch == null || branch.isBlank() || semester < 1 || semester > 8)
            throw new IllegalArgumentException("Invalid student profile");
        var events = new ArrayList<TimedEvent>();
        var seen = new HashSet<List<Object>>();
        for (Notice notice : notices) for (var event : notice.events()) {
            parse(notice, event, branch, semester).ifPresent(e -> {
                // Identical exam sittings repeated in separate notices are one event.
                // Different sittings, dates, types and paper codes remain distinct.
                String paper = value(event, "paperCode").toUpperCase(Locale.ROOT);
                String type = value(event, "examType").toUpperCase(Locale.ROOT);
                List<Object> identity = e.kind().equals("exam") && !paper.isEmpty() && !type.isEmpty()
                    ? List.of("exam", normalizeBranch(branch), semester, paper, type, e.start(), e.end())
                    : List.of(notice.id(), e.eventKey());
                if (seen.add(identity)) events.add(e);
            });
        }
        events.sort(Comparator.comparing(TimedEvent::start)
            .thenComparing(TimedEvent::eventKey).thenComparing(TimedEvent::noticeId));
        var conflicts = new ArrayList<Conflict>();
        for (int i = 0; i < events.size(); i++) for (int j = i + 1; j < events.size(); j++) {
            var a = events.get(i); var b = events.get(j);
            boolean aCutoff = a.kind().equals("deadline"), bCutoff = b.kind().equals("deadline");
            if (aCutoff && bCutoff) continue;
            if (aCutoff || bCutoff) {
                var cutoff = aCutoff ? a : b; var session = aCutoff ? b : a;
                if (session.kind().equals("exam") && !cutoff.start().isBefore(session.start())
                    && cutoff.start().isBefore(session.end()))
                    conflicts.add(new Conflict(session, cutoff, cutoff.start(), cutoff.start(), 0, "deadline-during-exam"));
                continue;
            }
            var start = b.start();
            var end = a.end().isBefore(b.end()) ? a.end() : b.end();
            if (start.isBefore(end))
                conflicts.add(new Conflict(a, b, start, end, Duration.between(start, end).toMinutes(), "overlap"));
        }
        return List.copyOf(conflicts);
    }

    private Optional<TimedEvent> parse(Notice notice, Map<String, String> event, String branch, int semester) {
        String key = value(event, "eventKey"), subject = value(event, "subject");
        String kind = value(event, "kind").toLowerCase(Locale.ROOT);
        String classification = EventClassification.classify(event);
        if (key.isEmpty() || key.startsWith("review|") || key.startsWith("legacy|")
            || subject.isEmpty() || !value(event, "reviewIssue").isEmpty()) return Optional.empty();
        if (kind.equals("exam") && (value(event, "branch").isEmpty() || value(event, "semester").isEmpty()
            || value(event, "paperCode").isEmpty() || value(event, "examType").isEmpty())) return Optional.empty();
        if (!kind.equals("exam") && !kind.equals("deadline")
            && !Set.of("Interview", "Workshop", "Scheduled").contains(classification)) return Optional.empty();
        if (!matches(value(event, "branch"), branch, true)
            || !matches(value(event, "semester"), String.valueOf(semester), false)
            || value(event, "eligibility").toLowerCase(Locale.ROOT).matches(".*(existing hostel residents|residents only).*"))
            return Optional.empty();
        try {
            var date = LocalDate.parse(value(event, "date"));
            String startDate = value(event, "startDate");
            LocalTime startTime = LocalTime.parse(kind.equals("deadline") && !value(event, "endTime").isEmpty()
                ? value(event, "endTime") : value(event, "startTime"));
            var start = LocalDateTime.of(startDate.isEmpty() || kind.equals("deadline") ? date : LocalDate.parse(startDate), startTime);
            var end = kind.equals("deadline") ? start : LocalDateTime.of(date, LocalTime.parse(value(event, "endTime")));
            if (!kind.equals("deadline") && !start.isBefore(end)) return Optional.empty();
            String pdf = value(event, "sourcePdfId");
            return Optional.of(new TimedEvent(notice.id(), key, subject, kind, value(event, "category"),
                start, end, pdf.isEmpty() ? notice.sourcePdfId() : pdf, value(event, "sourcePage")));
        } catch (DateTimeException ex) { return Optional.empty(); }
    }

    private String normalizeBranch(String s) {
        return s.strip().toUpperCase(Locale.ROOT).replaceFirst("^BT[\\s-]+", "").replaceAll("[\\s-]+", "");
    }
    private boolean matches(String values, String target, boolean branch) {
        if (values.isBlank()) return true;
        for (String part : values.split("[,|]")) {
            String normalized = branch ? normalizeBranch(part)
                : part.strip().toUpperCase(Locale.ROOT).replaceFirst("^SEM(?:ESTER)?\\s*", "");
            String wanted = branch ? normalizeBranch(target) : target.strip().toUpperCase(Locale.ROOT);
            if (normalized.equals("ALL") || normalized.equals(wanted)) return true;
        }
        return false;
    }
    private String value(Map<String, String> event, String key) {
        return Objects.toString(event.get(key), "").strip();
    }
}
