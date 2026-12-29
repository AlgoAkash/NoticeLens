package com.noticelens.extraction;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Extracts subject names from text tables with an explicit paper code and semester. */
public class AcademicEventDetector {
  private static final Pattern ROW = Pattern.compile(
      "(?i)\\b([A-Z]{2,5}\\d{3,4}[A-Z]?)\\h+(.+?)\\h+(?:REG(?:\\+COP)?|COP|REGULAR|THEORY|PRACTICAL)\\h+([1-8])\\h+([A-Z][A-Z0-9-]+)\\s*$");
  private static final Pattern BRANCH = Pattern.compile("(?i)\\bBranch:\\h*([A-Z0-9-]+)\\h*(?:\\||$)");
  private static final Pattern SUBJECT = Pattern.compile("(?i)^\\h*(?:subject|paper name)\\h*[:–-]\\h*(.{2,160})$");
  private static final Pattern FORM = Pattern.compile("(?i)\\b(?:exam(?:ination)?\\h+form|exam(?:ination)?\\h+registration)\\b");
  private final NoticeDateDetector dates = new NoticeDateDetector();

  public List<Map<String, String>> detect(String text) {
    var events = new ArrayList<Map<String, String>>();
    var seen = new java.util.HashSet<String>();
    String branch = "", subject = "";
    for (String line : text.split("\\R")) {
      var branchMatch = BRANCH.matcher(line);
      if (branchMatch.find()) branch = branchMatch.group(1).toUpperCase(Locale.ROOT);
      var subjectMatch = SUBJECT.matcher(line);
      if (subjectMatch.matches()) subject = subjectMatch.group(1).strip();
      var row = ROW.matcher(line);
      var foundDates = dates.detect(line);
      if (foundDates.size() != 1) continue;
      var date = foundDates.get(0);
      var event = new LinkedHashMap<String, String>();
      if (row.find()) {
        event.put("subject", row.group(2).strip());
        event.put("paperCode", row.group(1).toUpperCase(Locale.ROOT));
        event.put("semester", row.group(3));
        event.put("branch", branch.isEmpty() ? row.group(4).toUpperCase(Locale.ROOT) : branch);
        event.put("kind", "exam");
        event.put("category", "Exam");
      } else if (FORM.matcher(line).find() && date.deadline()) {
        event.put("subject", subject.isEmpty() ? "Exam form" : subject);
        event.put("kind", "deadline");
        event.put("category", "Exam form");
      } else if (!subject.isEmpty() && (date.deadline() || line.toLowerCase(Locale.ROOT).contains("exam"))) {
        event.put("subject", subject);
        event.put("kind", date.deadline() ? "deadline" : "exam");
        event.put("category", date.deadline() ? "Deadline" : "Exam");
      } else continue;
      event.put("date", date.date());
      if (seen.add(event.toString())) events.add(event);
      if (events.size() >= 2000) break;
    }
    return events;
  }
}
