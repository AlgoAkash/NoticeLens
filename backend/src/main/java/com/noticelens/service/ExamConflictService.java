package com.noticelens.service;

import com.noticelens.controller.ReviewedNoticeController.Notice;
import org.springframework.stereotype.Service;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

@Service
public class ExamConflictService {
    public record Exam(UUID noticeId, String paperCode, String subject,
                       String branch, String semester, String examType,
                       LocalDate date, LocalTime start, LocalTime end) {}

    public record Conflict(Exam first, Exam second) {}

    private String value(Map<String, String> event, String key) {
        return Objects.toString(event.get(key), "").trim();
    }

    private String normalize(Map<String, String> event, String key) {
        return value(event, key).toUpperCase(Locale.ROOT);
    }

    private Optional<Exam> parse(UUID id, Map<String, String> event) {
        boolean exam = "exam".equalsIgnoreCase(value(event, "kind"));
        boolean session = value(event, "category").matches("(?i)session|workshop")
                || value(event, "subject").toLowerCase(Locale.ROOT).contains("workshop");
        if ((!exam && !session) || !value(event, "reviewIssue").isEmpty()) {
            return Optional.empty();
        }
        String branch = normalize(event, "branch");
        String semester = value(event, "semester");
        String paper = normalize(event, "paperCode");
        String type = normalize(event, "examType");
        String subject = value(event, "subject");
        if (!exam && session) {
            if (paper.isEmpty()) paper = subject.toUpperCase(Locale.ROOT);
            if (type.isEmpty()) type = "SESSION";
        }
        if (branch.isEmpty() || !semester.matches("[1-8]")
                || paper.isEmpty() || type.isEmpty() || subject.isEmpty()) {
            return Optional.empty();
        }
        try {
            LocalDate date = LocalDate.parse(value(event, "date"));
            LocalTime start = LocalTime.parse(value(event, "startTime"));
            LocalTime end = LocalTime.parse(value(event, "endTime"));
            if (!start.isBefore(end)) return Optional.empty();
            return Optional.of(new Exam(id, paper, subject, branch,
                    semester, type, date, start, end));
        } catch (java.time.DateTimeException ex) {
            return Optional.empty();
        }
    }

    public List<Conflict> detect(List<Notice> notices) {
        List<Exam> exams = new ArrayList<>();
        Set<List<Object>> seen = new HashSet<>();
        for (Notice notice : notices) {
            for (var event : notice.events()) {
                parse(notice.id(), event).ifPresent(exam -> {
                    var key = List.<Object>of(exam.branch(), exam.semester(),
                            exam.paperCode(), exam.examType(), exam.date(),
                            exam.start(), exam.end());
                    if (seen.add(key)) exams.add(exam);
                });
            }
        }
        exams.sort(Comparator.comparing(Exam::date)
                .thenComparing(Exam::start));
        List<Conflict> conflicts = new ArrayList<>();
        for (int i = 0; i < exams.size(); i++) {
            Exam a = exams.get(i);
            for (int j = i + 1; j < exams.size(); j++) {
                Exam b = exams.get(j);
                if (!a.date().equals(b.date()) || !b.start().isBefore(a.end())) break;
                if (!a.branch().equals(b.branch())
                        || !a.semester().equals(b.semester())) continue;
                if (a.paperCode().equals(b.paperCode())
                        && a.examType().equals(b.examType())) continue;
                if (a.start().isBefore(b.end())) {
                    conflicts.add(new Conflict(a, b));
                }
            }
        }
        return List.copyOf(conflicts);
    }
}
