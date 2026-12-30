package com.noticelens;

import com.noticelens.extraction.PdfTextExtractor;
import com.noticelens.extraction.StructuredNoticeEventExtractor;
import com.noticelens.extraction.EventClassification;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class CompleteRegressionPackTest {
  private List<Map<String,String>> extract(String filename) throws Exception {
    try (var in = getClass().getResourceAsStream("/test-data/complete-regression/" + filename)) {
      assertNotNull(in);
      return new StructuredNoticeEventExtractor().extract(new PdfTextExtractor().extract(in.readAllBytes())).events();
    }
  }

  @Test void separateExamFieldsAndScheduledActivities() throws Exception {
    var exams = extract("06_exam_conflict_base.pdf");
    assertEquals(3, exams.size());
    assertEquals(List.of("BCS501", "BCS502", "ECE501"), exams.stream().map(e -> e.get("paperCode")).toList());
    assertEquals("10:30", exams.getLast().get("startTime"));
    assertEquals("THEORY", exams.getFirst().get("examType"));
    assertEquals("Hall C", exams.getLast().get("venue"));
    var activities = extract("07_cross_notice_conflicts.pdf");
    assertEquals(5, activities.size());
    assertEquals("Scheduled", EventClassification.classify(activities.getFirst()));
    assertEquals("Deadline", EventClassification.classify(activities.getLast().get("kind").equals("deadline")
        ? activities.getLast() : activities.get(3)));
  }

  @Test void uncertaintyRangesAndPolicy() throws Exception {
    var uncertain = extract("08_uncertainty_and_invalid.pdf");
    assertEquals(5, uncertain.size());
    assertTrue(uncertain.stream().allMatch(e -> e.containsKey("reviewIssue") && e.get("date").isEmpty()));
    assertTrue(extract("09_policy_no_action.pdf").isEmpty());
    var range = extract("12_multiformat_schedule.pdf").stream()
        .filter(e -> e.get("subject").equals("Multi-day exhibit")).findFirst().orElseThrow();
    assertEquals("2027-02-17", range.get("startDate"));
    assertEquals("2027-02-19", range.get("date"));
    assertEquals("16:00", range.get("endTime"));
  }

  @Test void opportunitiesAndWeeklyMilestones() throws Exception {
    var opportunities = extract("01_opportunities_calendar.pdf");
    assertEquals(10, opportunities.size());
    assertTrue(opportunities.stream().anyMatch(e -> e.get("subject").contains("Kickoff") && e.containsKey("reviewIssue")));
    assertTrue(opportunities.stream().noneMatch(e -> e.getOrDefault("date", "").equals("2026-12-27")));
    var build = opportunities.stream().filter(e -> e.get("subject").contains("Build and submission")).findFirst().orElseThrow();
    assertEquals("2027-01-02", build.get("startDate"));
    assertEquals("17:00", build.get("endTime"));
    assertEquals(6, extract("10_weekly_action_digest.pdf").size());
  }

  @Test void separateLabelledFieldsKeepTypeAndTimes() {
    var events = new StructuredNoticeEventExtractor().extractText("""
        Branch: CSIT
        Semester: 5
        Subject: Database Systems
        Paper code: BCS501
        Exam date: 2027-01-20
        Start time: 10:00
        End time: 12:00
        Reporting time: 09:30
        Exam type: Theory
        Venue: Hall A
        """).events();
    assertEquals(1, events.size());
    assertEquals("THEORY", events.getFirst().get("examType"));
    assertEquals("09:30", events.getFirst().get("reportingTime"));
    assertEquals("12:00", events.getFirst().get("endTime"));
  }
}
