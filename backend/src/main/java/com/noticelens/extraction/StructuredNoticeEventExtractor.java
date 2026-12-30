package com.noticelens.extraction;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Conservative, page-local timetable and labelled-action extraction. */
public class StructuredNoticeEventExtractor {
  public static final int MAX_EVENTS = 2000;
  private static final String CODE = "[A-Z]{2,5}\\d{3,4}[A-Z]?";
  private static final Pattern PAIR = Pattern.compile("(?i)^([A-Z][A-Z0-9-]*)\\s+Sem(?:ester)?\\s+([1-8])\\s*\\|\\s*(" + CODE + ")\\s+(.+)$");
  private static final Pattern CODE_TITLE = Pattern.compile("(?i)^(" + CODE + ")\\s+([^|]+)$");
  private static final Pattern ROW = Pattern.compile("(?i)\\b(" + CODE + ")\\s+(.+?)\\s+(REG(?:\\+COP)?|COP|REGULAR|THEORY|PRACTICAL|SUPPLEMENTARY)\\s+([1-8])\\s+([A-Z][A-Z0-9-]+)\\s*$");
  private static final Pattern BRANCH = Pattern.compile("(?i)\\bBranch\\s*:\\s*([A-Z0-9-]+)(?:\\s*\\||\\s*$)");
  private static final Pattern SEM = Pattern.compile("(?i)^Semester\\s*[:–-]?\\s*([1-8])\\b");
  private static final Pattern SUBJECT_LABEL = Pattern.compile("(?i)^(?:subject|paper name|course name)\\s*[:–-]\\s*(.+)$");
  private static final Pattern CODE_LABEL = Pattern.compile("(?i)^(?:subject code|paper code|course code)\\s*[:–-]\\s*(" + CODE + ")\\s*$");
  private static final Pattern EXAM_DATE = Pattern.compile("(?i)\\bexam(?:ination)?\\s+date\\b");
  private static final Pattern DATE_LABEL = Pattern.compile("(?i)^(?:(?:exam(?:ination)?\\s+)?date|date of exam(?:ination)?)\\s*[:–-]");
  private static final Pattern BLOCK_FIELD = Pattern.compile("(?i)^(?:subject|paper name|course name|subject code|paper code|course code|branch|semester|exam(?:ination)? date|date|date of exam(?:ination)?|exam type|venue|room|reporting time|start time|end time)\\s*[:–-]");
  private static final Pattern SCOPE = Pattern.compile("(?im)^\\s*(?:Ref|Notice ID|Synthetic schedule reference|Session)\\s*:\\s*([A-Z][A-Z0-9]*(?:/[A-Z0-9]+)*(?:-[A-Z0-9]+)?)");
  private static final Pattern TIME = Pattern.compile("(?i)\\b(0?[1-9]|1[0-2])[:.](\\d{2})\\s*(AM|PM)\\b");
  private static final Pattern VENUE = Pattern.compile("(?i)\\b(?:venue|room)\\s*:\\s*([^|]+)");
  private static final Pattern ACTION = Pattern.compile("(?i)\\b(exam(?:ination)? form|exam(?:ination)? registration|placement(?: interview| drive)?|assignment(?: submission)?|practical(?: exam)?|submission deadline)\\b");
  private static final Pattern PUBLISHED = Pattern.compile("(?i)^\\s*(?:issued|published|publication date|notice date|dated)\\s*[:–-]?");
  private static final Pattern WEEKDAY = Pattern.compile("(?i)^(Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday),?\\s+");
  private static final Pattern SECTION = Pattern.compile("(?i)^(?:B\\.?Tech\\s+)?([A-Z][A-Z0-9-]*)\\s*(?:[-–|]\\s*)?Sem(?:ester)?\\s*[: -]?\\s*([1-8])\\s*$");
  private static final Pattern INLINE_PAPER = Pattern.compile("(?i)^(?:Paper code|Subject code|Course code)\\s*:\\s*(" + CODE + ")\\s*\\|\\s*(.+)$");
  private static final Pattern CLOCK = Pattern.compile("(?i)\\b([01]?\\d|2[0-3]):([0-5]\\d)(?:\\s*(AM|PM)\\b)?");
  private final NoticeDateDetector dates = new NoticeDateDetector();

  public record Result(String series, List<Map<String, String>> events, List<String> issues) {}
  private record Subject(String branch, String semester, String code, String title, String evidence) {}

  public Result extract(PdfTextExtractor.Document document) {
    var tracker = new TrackerNoticeExtractor();
    if (tracker.supports(document)) return tracker.extract(document);
    String series = series(document.text());
    boolean dayFirst = document.text().toUpperCase(Locale.ROOT).contains("DD/MM/YYYY");
    var period = dates.period(document.text());
    var events = new ArrayList<Map<String, String>>();
    var issues = new ArrayList<String>();
    for (var page : document.pages()) {
      if (labelledTimetable(page, series, dayFirst, period, events, issues)) continue;
      if (separateLabelledTimetable(page, series, dayFirst, period, events, issues)) continue;
      String branch = "", semester = "", labelSubject = "", labelCode = "";
      String subjectEvidence = "", codeEvidence = "";
      Subject pending = null;
      for (int lineIndex = 0; lineIndex < page.lines().size(); lineIndex++) {
        String line = page.lines().get(lineIndex);
        Matcher pair = PAIR.matcher(line);
        if (pair.matches()) {
          if (pending != null) add(events, issues, series, pending, "exam", "Theory", "Exam", page.number(), pending.evidence(), List.of());
          branch = pair.group(1); semester = pair.group(2);
          pending = new Subject(branch, semester, pair.group(3), pair.group(4), line);
          continue;
        }
        // Some datesheets put the academic context in a section header and
        // the paper code and title on the line immediately before the date.
        Matcher paper = CODE_TITLE.matcher(line);
        if (paper.matches() && dates.matches(line, dayFirst, period).isEmpty()) {
          if (pending != null) add(events, issues, series, pending, "exam", "Theory", "Exam", page.number(), pending.evidence(), List.of());
          pending = new Subject(branch, semester, paper.group(1), paper.group(2).strip(), line);
          continue;
        }
        if (pending != null) {
          var nextDates = dates.matches(line, dayFirst, period);
          String prefix = nextDates.isEmpty() ? "" : line.substring(0, nextDates.get(0).start()).strip();
          boolean continuation = !nextDates.isEmpty() && (prefix.isEmpty()
              || prefix.matches("(?i)(Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday),?")
              || prefix.matches("(?i)(?:exam\\s+)?date\\s*:"));
          if (!continuation) {
            add(events, issues, series, pending, "exam", "Theory", "Exam", page.number(), pending.evidence(), List.of());
            pending = null;
          }
        }
        Matcher bm = BRANCH.matcher(line), sm = SEM.matcher(line);
        if (bm.find()) {
          String nextBranch = bm.group(1);
          if (!branch.isEmpty() && !branch.equalsIgnoreCase(nextBranch)) {
            boolean semesterHeaderImmediatelyBefore = lineIndex > 0
                && SEM.matcher(page.lines().get(lineIndex - 1)).find();
            if (!semesterHeaderImmediatelyBefore) semester = "";
            labelSubject = ""; labelCode = "";
          }
          branch = nextBranch;
        }
        if (sm.find()) {
          if (!semester.isEmpty() && !semester.equals(sm.group(1))) {
            labelSubject = ""; labelCode = "";
          }
          semester = sm.group(1);
        }
        Matcher subjectLabel = SUBJECT_LABEL.matcher(line), codeLabel = CODE_LABEL.matcher(line);
        // A labelled record may span adjacent metadata lines only. Prose or a
        // section heading ends the record, even when it contains a date.
        if (!BLOCK_FIELD.matcher(line).find()) {
          labelSubject = "";
          labelCode = "";
        }
        if (subjectLabel.matches()) {
          if (!labelSubject.isEmpty()) labelCode = "";
          labelSubject = subjectLabel.group(1).strip(); subjectEvidence = line; pending = null;
        }
        if (codeLabel.matches()) { labelCode = codeLabel.group(1); codeEvidence = line; pending = null; }
        var matches = dates.matches(line, dayFirst, period);
        if (PUBLISHED.matcher(line).find()) { pending = null; continue; }
        Matcher row = ROW.matcher(line);
        if (row.find() && !matches.isEmpty()) {
          var subject = new Subject(row.group(5), row.group(4), row.group(1), row.group(2), line);
          add(events, issues, series, subject, "exam", row.group(3), "Exam", page.number(), line, matches);
          pending = null;
        } else if (pending != null && !matches.isEmpty()) {
          add(events, issues, series, pending, "exam", "Theory", "Exam", page.number(), pending.evidence() + "\n" + line, matches);
          pending = null;
        } else {
          Matcher action = ACTION.matcher(line);
          if ((EXAM_DATE.matcher(line).find() || (!labelSubject.isEmpty() && DATE_LABEL.matcher(line).find())) && !matches.isEmpty()) {
            var subject = new Subject(branch, semester, labelCode, labelSubject.isEmpty() ? "Exam" : labelSubject, line);
            String evidence = (labelSubject.isEmpty() ? "" : subjectEvidence + "\n")
                + (labelCode.isEmpty() ? "" : codeEvidence + "\n") + line;
            add(events, issues, series, subject, "exam", "Exam", "Exam", page.number(), evidence, matches);
            labelSubject = ""; labelCode = "";
          } else if (!matches.isEmpty() && action.find()) {
            String label = action.group(1).strip();
            String kind = label.toLowerCase(Locale.ROOT).contains("practical") && !line.toLowerCase(Locale.ROOT).contains("deadline") ? "exam" : "deadline";
            var subject = new Subject(branch, semester, labelCode, labelSubject.isEmpty() ? label : labelSubject, line);
            add(events, issues, series, subject, kind, "", label, page.number(), line, matches);
          } else if (action.reset().find() && matches.isEmpty()
              && line.toLowerCase(Locale.ROOT).matches(".*(?:deadline|to be announced|tba|due|date).*")) {
            String label = action.group(1).strip();
            var subject = new Subject(branch, semester, labelCode, labelSubject.isEmpty() ? label : labelSubject, line);
            add(events, issues, series, subject, "deadline", "", label, page.number(), line, List.of());
          } else if (!matches.isEmpty() && matches.stream().anyMatch(m -> m.issue() != null)) {
            issues.add("Page " + page.number() + ": " + line);
          }
          // Only the immediately following date line may complete a paired row.
          pending = null;
        }
      }
      if (pending != null) add(events, issues, series, pending, "exam", "Theory", "Exam", page.number(), pending.evidence(), List.of());
    }
    var general = new GeneralNoticeExtractor().extract(document, series);
    if (!general.events().isEmpty()) {
      var undated = events.stream().filter(e -> !"exam".equals(e.get("kind"))
          && "Missing date".equals(e.get("reviewIssue"))
          && general.events().stream().noneMatch(g -> g.getOrDefault("subject", "").toLowerCase(Locale.ROOT)
              .contains(e.getOrDefault("subject", "").toLowerCase(Locale.ROOT)))).toList();
      events.removeIf(e -> !e.get("kind").equals("exam"));
      events.addAll(general.events());
      events.addAll(undated);
      issues.addAll(general.issues());
    }
    var counts = new java.util.HashMap<String, Integer>();
    for (var event : events) counts.merge(event.get("eventKey"), 1, Integer::sum);
    for (var event : events) {
      if (counts.get(event.get("eventKey")) > 1) {
        event.put("reviewIssue", "Duplicate identity; confirm distinct event identities");
        issues.add("Page " + event.get("sourcePage") + ": duplicate identity — " + event.get("subject"));
      }
    }
    if (events.size() > MAX_EVENTS) throw new IllegalArgumentException("Notice exceeds " + MAX_EVENTS + " events.");
    return new Result(series, List.copyOf(events), List.copyOf(issues));
  }

  private boolean separateLabelledTimetable(PdfTextExtractor.Page page, String series, boolean dayFirst,
      NoticeDateDetector.Period period, List<Map<String,String>> events, List<String> issues) {
    if (page.lines().stream().noneMatch(l -> l.matches("(?i)^\\s*exam type\\s*:.*"))
        || page.lines().stream().noneMatch(l -> SUBJECT_LABEL.matcher(l.strip()).matches())) return false;
    String branch = "", semester = "", code = "", title = "", type = "Exam", evidence = "";
    List<NoticeDateDetector.Match> found = List.of();
    boolean emitted = false;
    var lines = new ArrayList<>(page.lines());
    lines.add("");
    for (String raw : lines) {
      String line = raw.strip();
      Matcher section = SECTION.matcher(line), bm = BRANCH.matcher(line), sm = SEM.matcher(line);
      Matcher subject = SUBJECT_LABEL.matcher(line), paper = CODE_LABEL.matcher(line);
      boolean boundary = !BLOCK_FIELD.matcher(line).find() || section.matches()
          || bm.find() || sm.find() || (subject.matches() && !title.isEmpty())
          || (paper.matches() && !code.isEmpty());
      if (boundary && (!code.isEmpty() || !title.isEmpty())) {
        add(events, issues, series, new Subject(branch, semester, code, title.isEmpty() ? "Exam" : title, evidence),
            "exam", type, "Exam", page.number(), evidence, found);
        applyClock(events.getLast(), evidence);
        code = ""; title = ""; type = "Exam"; evidence = ""; found = List.of(); emitted = true;
      }
      if (section.matches()) { branch = section.group(1); semester = section.group(2); }
      else if (bm.find(0)) { branch = bm.group(1); }
      else if (sm.find(0)) { semester = sm.group(1); }
      else if (BLOCK_FIELD.matcher(line).find()) {
        if (subject.matches()) title = subject.group(1).strip();
        if (paper.matches()) code = paper.group(1);
        if (!code.isEmpty() || !title.isEmpty()) {
          evidence += (evidence.isEmpty() ? "" : "\n") + line;
          if (DATE_LABEL.matcher(line).find()) found = dates.matches(line, dayFirst, period);
          Matcher tm = Pattern.compile("(?i)^exam type\\s*:\\s*([^|]+)").matcher(line);
          if (tm.find()) type = tm.group(1).strip();
        }
      }
    }
    return emitted;
  }

  // A paper owns only the adjacent labelled fields up to the next paper or section.
  private boolean labelledTimetable(PdfTextExtractor.Page page, String series, boolean dayFirst,
      NoticeDateDetector.Period period, List<Map<String,String>> events, List<String> issues) {
    if (page.lines().stream().noneMatch(l -> INLINE_PAPER.matcher(l.strip()).matches())
        || page.lines().stream().noneMatch(l -> SECTION.matcher(l.strip()).matches())) return false;
    String branch = "", semester = "", code = "", title = "", type = "Exam", evidence = "";
    List<NoticeDateDetector.Match> found = List.of();
    boolean emitted = false;
    var lines = new ArrayList<>(page.lines());
    lines.add("");
    for (String raw : lines) {
      String line = raw.strip();
      Matcher section = SECTION.matcher(line), paper = INLINE_PAPER.matcher(line);
      boolean boundary = section.matches() || paper.matches() || line.isEmpty();
      if (boundary && !code.isEmpty()) {
        int before = events.size();
        add(events, issues, series, new Subject(branch, semester, code, title, evidence),
            "exam", type, "Exam", page.number(), evidence, found);
        var event = events.get(before);
        applyClock(event, evidence);
        code = ""; title = ""; type = "Exam"; evidence = ""; found = List.of();
        emitted = true;
      }
      if (section.matches()) { branch = section.group(1).toUpperCase(Locale.ROOT); semester = section.group(2); }
      else if (paper.matches()) {
        code = paper.group(1); title = paper.group(2).strip(); evidence = line;
      } else if (!code.isEmpty() && BLOCK_FIELD.matcher(line).find()) {
        evidence += "\n" + line;
        if (DATE_LABEL.matcher(line).find()) found = dates.matches(line, dayFirst, period);
        if (line.matches("(?i).*\\bexam type\\s*:.*")) {
          Matcher m = Pattern.compile("(?i)\\bexam type\\s*:\\s*([^|]+)").matcher(line);
          if (m.find()) type = m.group(1).strip();
        }
      } else if (!code.isEmpty()) {
        add(events, issues, series, new Subject(branch, semester, code, title, evidence),
            "exam", type, "Exam", page.number(), evidence, found);
        applyClock(events.getLast(), evidence);
        code = ""; title = ""; type = "Exam"; evidence = ""; found = List.of(); emitted = true;
      }
    }
    return emitted;
  }

  private static void applyClock(Map<String,String> event, String evidence) {
    // Read only the date/time field, so reporting times remain separate.
    for (String line : evidence.split("\\R")) {
      Matcher field = Pattern.compile("(?i)^(start time|end time|reporting time)\\s*:").matcher(line);
      if (field.find()) {
        Matcher clock = CLOCK.matcher(line);
        if (clock.find()) {
          int h = Integer.parseInt(clock.group(1));
          if (clock.group(3) != null) h = h % 12 + (clock.group(3).equalsIgnoreCase("PM") ? 12 : 0);
          String key = switch (field.group(1).toLowerCase(Locale.ROOT)) {
            case "start time" -> "startTime";
            case "end time" -> "endTime";
            default -> "reportingTime";
          };
          event.put(key, String.format(Locale.ROOT, "%02d:%s", h, clock.group(2)));
        }
      }
      if (!DATE_LABEL.matcher(line).find()) continue;
      var times = new ArrayList<String>();
      Matcher m = CLOCK.matcher(line);
      while (m.find()) {
        int h = Integer.parseInt(m.group(1));
        if (m.group(3) != null) h = h % 12 + (m.group(3).equalsIgnoreCase("PM") ? 12 : 0);
        times.add(String.format(Locale.ROOT, "%02d:%s", h, m.group(2)));
      }
      if (!times.isEmpty()) event.put("startTime", times.getFirst());
      if (times.size() == 2) event.put("endTime", times.getLast());
    }
  }

  public Result extractText(String text) {
    var pages = new ArrayList<PdfTextExtractor.Page>();
    for (String page : text.split("\\f", -1))
      pages.add(new PdfTextExtractor.Page(pages.size()+1, List.of(page.split("\\R"))));
    return extract(new PdfTextExtractor.Document(text, pages));
  }

  private static String series(String text) {
    Matcher m = SCOPE.matcher(text);
    // Prefer an explicit notice identifier over a session header.
    String fallback = "";
    while (m.find()) {
      String prefix = text.substring(m.start(), m.end()).toLowerCase(Locale.ROOT);
      if (!prefix.startsWith("session")) return m.group(1).toUpperCase(Locale.ROOT).replaceFirst("-(?:R\\d+|A)$", "");
      fallback = m.group(1).toUpperCase(Locale.ROOT);
    }
    return fallback;
  }

  private void add(List<Map<String,String>> events, List<String> issues, String series, Subject s,
      String kind, String type, String category, int page, String evidence, List<NoticeDateDetector.Match> matches) {
    var e = new LinkedHashMap<String,String>();
    e.put("subject", s.title().strip()); e.put("paperCode", s.code().toUpperCase(Locale.ROOT));
    e.put("branch", s.branch().toUpperCase(Locale.ROOT)); e.put("semester", s.semester());
    e.put("kind", kind); e.put("category", category); e.put("examType", type.toUpperCase(Locale.ROOT));
    if (!kind.equals("exam")) {
      String qualifier = !s.code().isBlank() ? s.code() : !s.title().equalsIgnoreCase(category) ? s.title() : "";
      e.put("action", category + (qualifier.isEmpty() ? "" : "|" + qualifier));
    }
    e.put("sourcePage", Integer.toString(page)); e.put("evidence", evidence);
    String issue = matches.isEmpty() ? "Missing date" : matches.size() == 1 ? matches.get(0).issue() : "Multiple dates in event row";
    String date = matches.size() == 1 ? matches.get(0).date() : "";
    Matcher weekday = WEEKDAY.matcher(evidence.substring(evidence.lastIndexOf('\n')+1));
    if (issue == null && weekday.find()) {
      String actual = LocalDate.parse(date).getDayOfWeek().getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH);
      if (!actual.equalsIgnoreCase(weekday.group(1))) issue = "Weekday contradicts date";
    }
    var times = new ArrayList<String>();
    Matcher tm = TIME.matcher(evidence);
    while (tm.find()) {
      int hour = Integer.parseInt(tm.group(1)), minute = Integer.parseInt(tm.group(2));
      if (minute > 59) { issue = "Invalid time"; continue; }
      int h = hour % 12 + (tm.group(3).equalsIgnoreCase("PM") ? 12 : 0);
      times.add(String.format(Locale.ROOT, "%02d:%02d", h, minute));
    }
    if (times.size() > 3) issue = "Too many times in event row";
    if (times.size() == 3) e.put("reportingTime", times.get(0));
    if (times.size() >= 2) {
      e.put("startTime", times.get(times.size()-2)); e.put("endTime", times.get(times.size()-1));
      if (e.get("startTime").compareTo(e.get("endTime")) >= 0) issue = "Contradictory time range";
    } else if (times.size() == 1) e.put("startTime", times.get(0));
    Matcher venue = VENUE.matcher(evidence);
    if (venue.find()) e.put("venue", venue.group(1).strip());
    e.put("date", issue == null ? date : "");
    if (issue != null) { e.put("reviewIssue", issue); issues.add("Page " + page + ": " + issue + " — " + s.title()); }
    boolean identity = !s.code().isBlank() && !s.branch().isBlank() && !s.semester().isBlank();
    if (kind.equals("exam") && !identity) {
      e.put("reviewIssue", "Missing exam identity"); issues.add("Page " + page + ": missing exam identity — " + s.title());
    }
    e.put("eventKey", key(series, kind, s.branch(), s.semester(), s.code(), type, e.getOrDefault("action", s.title())));
    events.add(e);
  }

  public static String key(String series, String kind, String branch, String semester, String code, String type, String action) {
    String identity = kind.equals("exam")
        ? String.join("|", norm(series), "exam", norm(branch), norm(semester), norm(code), norm(type))
        : String.join("|", norm(series), norm(kind), norm(branch), norm(semester), norm(action));
    return identity;
  }
  private static String norm(String s) { return s == null ? "" : s.strip().toUpperCase(Locale.ROOT).replaceAll("\\s+", " "); }
}
