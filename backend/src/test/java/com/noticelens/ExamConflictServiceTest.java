package com.noticelens;

import com.noticelens.controller.ReviewedNoticeController.Notice;
import com.noticelens.service.ExamConflictService;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ExamConflictServiceTest {
    private final ExamConflictService service = new ExamConflictService();

    @Test
    void detectsOverlappingCampusSessions() {
        var a = Map.of("kind", "deadline", "category", "Session", "subject", "Industry skills workshop",
            "branch", "CSIT", "semester", "5", "date", "2027-01-22", "startTime", "11:30", "endTime", "13:00");
        var b = Map.of("kind", "deadline", "category", "Session", "subject", "Prototype review",
            "branch", "CSIT", "semester", "5", "date", "2027-01-22", "startTime", "11:00", "endTime", "12:30");
        assertEquals(1, service.detect(List.of(notice(List.of(a, b)))).size());
    }

    private Map<String, String> exam(String code, String branch,
            String semester, String date, String start, String end) {
        return Map.of("kind", "exam", "paperCode", code,
            "subject", code, "branch", branch, "semester", semester,
            "examType", "REGULAR", "date", date,
            "startTime", start, "endTime", end);
    }

    private Notice notice(List<Map<String, String>> events) {
        return new Notice(UUID.randomUUID(), "Test exams", "Synthetic",
            "Test schedule", List.of(), events, List.of(), "TEST");
    }

    @Test
    void detectsOverlappingExamsAcrossNotices() {
        var a = exam("A101", "CSIT", "5", "2027-01-10", "09:00", "12:00");
        var b = exam("B102", "csit", "5", "2027-01-10", "11:00", "13:00");
        var conflicts = service.detect(List.of(notice(List.of(a)), notice(List.of(b))));
        assertEquals(1, conflicts.size());
        assertEquals("A101", conflicts.getFirst().first().paperCode());
        assertEquals("B102", conflicts.getFirst().second().paperCode());
    }

    @Test
    void allowsAdjacentExams() {
        var a = exam("A101", "CSIT", "5", "2027-01-10", "09:00", "12:00");
        var b = exam("B102", "CSIT", "5", "2027-01-10", "12:00", "15:00");
        assertTrue(service.detect(List.of(notice(List.of(a, b)))).isEmpty());
    }

    @Test
    void ignoresDifferentAudienceOrDate() {
        var a = exam("A101", "CSIT", "5", "2027-01-10", "09:00", "12:00");
        var b = exam("B102", "CSE", "5", "2027-01-10", "09:00", "12:00");
        var c = exam("C103", "CSIT", "6", "2027-01-10", "09:00", "12:00");
        var d = exam("D104", "CSIT", "5", "2027-01-11", "09:00", "12:00");
        assertTrue(service.detect(List.of(notice(List.of(a, b, c, d)))).isEmpty());
    }

    @Test
    void skipsIncompleteAndFlaggedEvents() {
        var a = exam("A101", "CSIT", "5", "2027-01-10", "09:00", "12:00");
        var b = new HashMap<>(exam("B102", "CSIT", "5", "2027-01-10", "09:00", "12:00"));
        b.put("reviewIssue", "Uncertain exam");
        var c = exam("C103", "CSIT", "5", "2027-01-10", "", "12:00");
        assertTrue(service.detect(List.of(notice(List.of(a, b, c)))).isEmpty());
    }

    @Test
    void repeatedExamDoesNotDuplicateConflict() {
        var a = exam("A101", "CSIT", "5", "2027-01-10", "09:00", "12:00");
        var b = exam("B102", "CSIT", "5", "2027-01-10", "10:00", "12:00");
        assertEquals(1, service.detect(List.of(notice(List.of(a, b)),
            notice(List.of(a)))).size());
    }

    @Test
    void detectsInstantSubmissionCutoffsDuringExams() {
        var exam = exam("A101", "CSIT", "5", "2027-01-10", "09:00", "12:00");
        var base = Map.of("kind", "deadline", "subject", "Lab submission",
            "branch", "CSIT", "semester", "5", "date", "2027-01-10");
        var during = new HashMap<>(base);
        during.put("startTime", "10:30");
        var start = new HashMap<>(base);
        start.put("startTime", "09:00");
        var end = new HashMap<>(base);
        end.put("startTime", "12:00");
        var other = new HashMap<>(during);
        other.put("branch", "ECE");
        var uncertain = new HashMap<>(during);
        uncertain.put("reviewIssue", "Unconfirmed");
        var conflicts = service.detectDeadlineConflicts(List.of(notice(List.of(exam)),
            notice(List.of(during, start, end, other, base, uncertain))));
        assertEquals(2, conflicts.size());
        assertEquals(java.time.LocalTime.of(10, 30), conflicts.getFirst().deadline().cutoff());
    }
}
