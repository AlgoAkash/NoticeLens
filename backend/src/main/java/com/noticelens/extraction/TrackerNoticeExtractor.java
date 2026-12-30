package com.noticelens.extraction;

import java.time.*;
import java.time.format.TextStyle;
import java.util.*;
import java.util.regex.*;

/** Extracts snapshot schedules from headed, multi-event trackers. */
public class TrackerNoticeExtractor {
  private static final Pattern PERIOD = Pattern.compile("(?i)\\b([a-z]{3,9})\\s+(20\\d{2})\\s*[–—-]\\s*([a-z]{3,9})\\s+(20\\d{2})");
  private static final String M = NoticeDateDetector.MONTH;
  private static final Pattern DATE = Pattern.compile("(?i)(?<![\\d:])\\b(?:(\\d{1,2})\\s+(" + M + ")|(" + M + ")\\s+(\\d{1,2})(?![\\d:]))(?:,?\\s+(20\\d{2}))?\\b");
  private static final Pattern TIME = Pattern.compile("\\b([01]?\\d|2[0-3]):([0-5]\\d)\\b");
  private static final Pattern STATUS = Pattern.compile("(?i)^(REGISTERED|PENDING|SUBMITTED(?: R\\d+)?|REG\\. CHECK|\\d+/\\d+ R\\d+|NOT VERIFIED|RESULT PENDING)$");
  private static final Pattern EXAM = Pattern.compile("^\\s*(\\d{1,2}\\s+" + M + ")\\s+(.+)$", Pattern.CASE_INSENSITIVE);
  private static final Pattern HEADING = Pattern.compile("(?i)^(?:event|event name|competition)\\s*:\\s*(.+)");
  private static final Pattern TIMING = Pattern.compile("(?i)^(?:timing|schedule|dates)\\s*:\\s*(.*)");

  public boolean supports(PdfTextExtractor.Document doc) {
    if (!PERIOD.matcher(doc.text()).find()) return false;
    boolean headedTiming = doc.pages().stream().anyMatch(p -> {
      var lines = p.lines();
      for (int i = 0; i < lines.size(); i++) {
        String line = lines.get(i).strip();
        if (HEADING.matcher(line).matches()
            && i + 1 < lines.size()) return true;
        if (STATUS.matcher(line).matches() && i + 2 < lines.size()) {
          for (int j = i + 2; j < Math.min(i + 6, lines.size()); j++)
            if (TIMING.matcher(lines.get(j).strip()).matches()) return true;
        }
      }
      return false;
    });
    return headedTiming;
  }

  private static Month month(String s) {
    for (Month m : Month.values()) if (m.getDisplayName(TextStyle.FULL, Locale.ENGLISH).toLowerCase(Locale.ROOT)
        .startsWith(s.toLowerCase(Locale.ROOT))) return m;
    throw new IllegalArgumentException("Unknown month");
  }

  private record DateToken(LocalDate date, int start, int end) {}
  private List<DateToken> dates(String text, YearMonth first, YearMonth last) {
    var result = new ArrayList<DateToken>();
    var matcher = DATE.matcher(text);
    while (matcher.find()) {
      try {
        int day = Integer.parseInt(matcher.group(1) != null ? matcher.group(1) : matcher.group(4));
        Month mon = month(matcher.group(2) != null ? matcher.group(2) : matcher.group(3));
        var candidates = new ArrayList<LocalDate>();
        if (matcher.group(5) != null) candidates.add(LocalDate.of(Integer.parseInt(matcher.group(5)), mon, day));
        else for (int y = first.getYear(); y <= last.getYear(); y++) {
          try {
            var d = LocalDate.of(y, mon, day);
            if (!YearMonth.from(d).isBefore(first) && !YearMonth.from(d).isAfter(last)) candidates.add(d);
          } catch (DateTimeException ignored) {}
        }
        result.add(new DateToken(candidates.size() == 1 ? candidates.get(0) : null, matcher.start(), matcher.end()));
      } catch (RuntimeException ex) {
        result.add(new DateToken(null, matcher.start(), matcher.end()));
      }
    }
    return result;
  }

  private String classification(String text) {
    String s = text.toLowerCase(Locale.ROOT);
    if (s.contains("exam")) return "Exam";
    if (s.contains("interview")) return "Interview";
    if (s.contains("assessment")) return "Assessment";
    if (s.contains("review")) return "Review";
    if (s.contains("shortlist") || s.contains("finalist")) return "Selection";
    if (s.contains("finale")) return "Finale";
    if (s.contains("evaluation") || s.contains("judging")) return "Evaluation";
    if (s.contains("result")) return "Results";
    if (s.contains("confirmation")) return "Confirmation";
    if (s.contains("applications open") || s.contains("applications close")) return "Application";
    if (s.matches(".*\\b(registration|register|profile review|team formation)\\b.*")) return "Registration";
    if (s.matches(".*\\b(kickoff|starts|start|opens|opening)\\b.*")) return "Kickoff";
    if (s.matches(".*\\b(submit|submission|deadline|due|closes|close|cutoff|cut-off|r[123]|round)\\b.*")) return "Submission";
    return "Milestone";
  }

  public StructuredNoticeEventExtractor.Result extract(PdfTextExtractor.Document doc) {
    var period = PERIOD.matcher(doc.text());
    if (!period.find()) return new StructuredNoticeEventExtractor.Result("", List.of(), List.of("Document period missing"));
    YearMonth first = YearMonth.of(Integer.parseInt(period.group(2)), month(period.group(1)));
    YearMonth last = YearMonth.of(Integer.parseInt(period.group(4)), month(period.group(3)));
    if (last.isBefore(first) || last.getYear() - first.getYear() > 1)
      throw new IllegalArgumentException("Uncertain document period.");
    String series = "TRACKER-" + first + "-" + last;
    var events = new LinkedHashMap<String, Map<String,String>>();
    var issues = new ArrayList<String>();
    for (var page : doc.pages()) {
      var lines = page.lines().stream().map(String::strip).toList();
      String heading = "";
      boolean pending = false;
      String registrationStatus = "";
      boolean examList = false;
      for (int i = 0; i < lines.size(); i++) {
        String line = lines.get(i);
        if (STATUS.matcher(line).matches() && i + 1 < lines.size()) {
          pending = line.equalsIgnoreCase("PENDING");
          registrationStatus = switch (line.toUpperCase(Locale.ROOT)) {
            case "NOT VERIFIED" -> "Unverified";
            case "REG. CHECK" -> "Check registration";
            case "PENDING" -> "Pending";
            case "REGISTERED" -> "Registered";
            default -> "";
          };
          heading = lines.get(++i); continue;
        }
        var namedHeading = HEADING.matcher(line);
        if (namedHeading.matches()) {
          heading = namedHeading.group(1).strip();
          pending = false;
          registrationStatus = "";
          continue;
        }
        var timingLine = TIMING.matcher(line);
        if (timingLine.matches() && !heading.isBlank()) {
          String timing = timingLine.group(1).strip();
          while (i + 1 < lines.size() && !lines.get(i + 1).startsWith("Project rules:")
              && !lines.get(i + 1).startsWith("Next action:")
              && !HEADING.matcher(lines.get(i + 1)).matches()
              && !TIMING.matcher(lines.get(i + 1)).matches()
              && !STATUS.matcher(lines.get(i + 1)).matches()) {
            timing += " " + lines.get(++i);
          }
          StringBuilder context = new StringBuilder();
          for (int k = i + 1; k < lines.size() && !STATUS.matcher(lines.get(k)).matches(); k++)
            context.append(' ').append(lines.get(k));
          boolean prototype = context.toString().toLowerCase(Locale.ROOT).contains("submit prototype");
          parseTiming(heading, timing, prototype, pending, page.number(), series, first, last, events, issues);
          String owner = heading.split("[|]")[0].strip() + " · ";
          if (!registrationStatus.isEmpty()) {
            for (var event : events.values()) {
              if (!event.getOrDefault("subject", "").startsWith(owner)) continue;
              event.put("registrationStatus", registrationStatus);
              if (registrationStatus.equals("Unverified") && event.getOrDefault("category", "").startsWith("Registration"))
                event.putIfAbsent("reviewIssue", "Registration unverified");
            }
          }
          continue;
        }
        // The exam-first plan is a date-first list, separate from the tracker cards.
        if (line.equals("Your university papers")) { examList = true; continue; }
        if (examList) {
          var exam = EXAM.matcher(line);
          if (exam.matches()) {
            var ds = dates(exam.group(1), first, last);
            if (!ds.isEmpty()) add("University exams", exam.group(2), "Exam", ds.get(0).date(), null,
                "", "", page.number(), line, series, events, issues, "");
          } else if (!line.isBlank()) examList = false;
        }
      }
    }
    if (events.size() > StructuredNoticeEventExtractor.MAX_EVENTS) throw new IllegalArgumentException("Too many tracker events.");
    return new StructuredNoticeEventExtractor.Result(series, List.copyOf(events.values()), List.copyOf(issues));
  }

  private void parseTiming(String heading, String timing, boolean prototype, boolean pending, int page, String series, YearMonth first,
      YearMonth last, Map<String,Map<String,String>> events, List<String> issues) {
    heading = heading.split("[|]")[0].strip();
    timing = timing.replaceAll("(?i)(?<![\\d:])([1-9]|[12]\\d|3[01])[–—-](\\d{1,2})\\s+(" + M + ")\\b", "$1 $3–$2 $3")
        .replaceAll("(?i)\\(midnight at (?:the )?start of [^)]*\\)", "")
        .replaceAll("(?i)(build opens [^;]+);\\s*submit by\\s+", "$1–")
        .replaceAll("(?i)\\(organizer;\\s*Unstop listing had ([^)]*)\\)", "(organizer / Unstop listing had $1)")
        .replaceAll("(?i);\\s*portal initially", ", portal initially")
        .replaceAll("(?i);\\s*closes\\s+", " closes ")
        .replaceAll("(?i),\\s*(?=(?:applications close|shortlist/mentoring|prototype due|finalists|finale|evaluation after)\\b)", "; ");
    for (String clause : timing.split(";|(?<=\\.)\\s+(?=[A-Z])")) {
      if (clause.matches("(?is).*(status reference|not a new event|not a\\s+kickoff|no registration receipt|do not assume|prior planning document).*")) continue;
      if (clause.matches("(?is).*future kickoff.*(?:not been announced|not announced).*")) {
        add(heading, "Kickoff", "Kickoff", null, null, "", "", page, clause, series, events, issues, "Date not confirmed");
        continue;
      }
      if (clause.matches("(?is).*\\bas of\\b.*") || clause.matches("(?is).*public listing prints.*")) continue;
      var ds = dates(clause, first, last);
      if (ds.isEmpty()) {
        if (clause.matches("(?i).*(TBD|not yet published|exact cutoff.*not yet).*"))
          add(heading, "Unconfirmed schedule", "Milestone", null, null, "", "", page, clause, series, events, issues, "Date not confirmed");
        continue;
      }
      for (int j = 0; j < ds.size(); j++) {
        var d = ds.get(j);
        int begin = j == 0 ? 0 : ds.get(j - 1).end();
        String prefix = clause.substring(begin, d.start()).strip();
        // An alternate listing is evidence of a conflict, not a new milestone.
        if (prefix.toLowerCase(Locale.ROOT).contains("listing had")) {
          String owner = heading + " · ";
          Map<String,String> previous = null;
          for (var candidate : events.values())
            if (candidate.getOrDefault("subject", "").startsWith(owner)) previous = candidate;
          if (previous != null && !Objects.equals(previous.get("date"), d.date() == null ? "" : d.date().toString())) {
            previous.put("reviewIssue", "Conflicting source schedules");
            issues.add("Page " + page + ": conflicting " + previous.get("subject"));
          }
          continue;
        }
        String suffix = clause.substring(d.end(), j + 1 < ds.size() ? ds.get(j + 1).start() : clause.length());
        var round = Pattern.compile("(?i)\\b(R[1-9]|PS|AMA)\\b").matcher(prefix);
        String label = "";
        while (round.find()) label = round.group(1).toUpperCase(Locale.ROOT);
        String lower = prefix.toLowerCase(Locale.ROOT);
        if (lower.contains("confirm your team")) label = "Confirmation";
        else if (lower.contains("proposal")) label = "Proposal deadline";
        else if (lower.contains("evaluation after")) label = "Evaluation";
        else if (lower.contains("shortlist")) label = "Shortlist";
        else if (lower.contains("finalists")) label = "Finalists";
        else if (lower.contains("finale")) label = "Finale";
        else if (lower.contains("confirm/modify")) label = "Confirmation";
        else if (lower.contains("build opens")) label = "Build and submission";
        else if (lower.contains("profile review")) label = "Profile review";
        else if (lower.contains("team formation")) label = "Team formation";
        else if (lower.contains("ai interview")) label = "AI interview";
        else if (lower.contains("assessment")) label = "Assessment";
        else if (lower.contains("learning")) label = "Learning";
        else if (lower.contains("applications opened")) label = "Applications open";
        else if (lower.contains("applications close")) label = "Applications close";
        else if (lower.contains("start by")) label = "Start confirmation";
        else if (lower.contains("starts") && label.isEmpty()) label = "Kickoff";
        else if (lower.contains("challenge day")) label = "Challenge day";
        else if (lower.contains("judging")) label = "Judging";
        else if (lower.contains("registration") || lower.contains("register")) {
          label = lower.matches(".*\\b(opened|opens|opening)\\b.*") ? "Registration opens"
              : lower.matches(".*\\b(close|closes|cutoff|deadline)\\b.*") ? "Registration closes" : "Registration";
        }
        else if (lower.contains("prototype") || (prototype && lower.contains("project submission"))) label = "Prototype submission";
        else if (lower.contains("results")) label = "Results";
        else if (label.isEmpty() && (lower.contains("kickoff") || lower.contains("starts"))) label = "Kickoff";
        else if (label.isEmpty() && (lower.contains("submit") || lower.contains("submission"))) label = "Submission";
        String category = label.equals("Proposal deadline") || label.equals("Build and submission")
            ? "Submission" : classification(label.isEmpty() ? prefix : label);
        if (label.equals("Registration opens")) category = "Registration opening";
        if (label.matches("R[1-9]")) category = "Submission";
        if (label.isEmpty()) label = category;
        String startTime = immediateTime(suffix);
        LocalDate end = null;
        String endTime = "";
        var sameDayTimes = Pattern.compile("^\\s*([01]?\\d|2[0-3]):([0-5]\\d)\\s*[–—-]\\s*([01]?\\d|2[0-3]):([0-5]\\d)\\b").matcher(suffix);
        if (sameDayTimes.find()) {
          endTime = String.format(Locale.ROOT, "%02d:%s", Integer.parseInt(sameDayTimes.group(3)), sameDayTimes.group(4));
        }
        if (j + 1 < ds.size() && suffix.matches("(?is)\\s*(?:\\d{1,2}:\\d{2}\\s*)?(?:[–—-]|(?:and\\s+)?closes|,\\s*mandatory individually by)\\s*")) {
          var next = ds.get(++j);
          end = next.date();
          String tail = clause.substring(next.end(), j + 1 < ds.size() ? ds.get(j + 1).start() : clause.length());
          endTime = immediateTime(tail);
          var opening = Pattern.compile("(?i)(\\d{1,2}:\\d{2})\\s+opening").matcher(tail);
          var closing = Pattern.compile("(?i)(\\d{1,2}:\\d{2})\\s+close").matcher(tail);
          if (startTime.isEmpty() && opening.find()) startTime = opening.group(1);
          if (endTime.isEmpty() && closing.find()) endTime = closing.group(1);
        }
        String issue = "";
        if (lower.matches("(?s).*\\bafter\\s*$")) {
          issue = "Occurs after the stated date; exact date unconfirmed";
          end = null;
        }
        if (label.equals("Confirmation") && clause.toLowerCase(Locale.ROOT).contains("confirm/modify")) {
          category = "Confirmation";
          if (pending) issue = "Confirmation pending";
        }
        if (clause.matches("(?i).*(stale|dates conflict).*")) issue = "Schedule needs verification";
        if (clause.matches("(?i).*(if selected|if shortlisted|qualified teams only).*")) issue = "Conditional round";
        if (clause.matches("(?i).*(public listing prints|despite).*")) issue = "Historical or conflicting schedule";
        LocalDate eventDate = issue.startsWith("Occurs after") ? null : d.date();
        add(heading, label, category, eventDate, end, startTime, endTime,
            page, clause.strip(), series, events, issues, issue);
      }
    }
    if (timing.toLowerCase(Locale.ROOT).contains("sponsor deadline")
        && timing.toLowerCase(Locale.ROOT).contains("unstop lists registration deadline")) {
      String owner = heading + " · ";
      var candidates = events.values().stream().filter(e -> e.getOrDefault("subject", "").startsWith(owner)
          && Set.of("Registration", "Submission").contains(e.getOrDefault("category", ""))).toList();
      if (candidates.size() == 2 && Objects.equals(candidates.get(0).get("date"), candidates.get(1).get("date"))
          && !Objects.equals(candidates.get(0).get("startTime"), candidates.get(1).get("startTime"))) {
        candidates.forEach(e -> e.put("reviewIssue", "Different source cutoffs; verify scope"));
        issues.add("Page " + page + ": verify the source cutoffs for " + heading);
      }
    }
  }

  private String immediateTime(String suffix) {
    var m = Pattern.compile("^\\s*([01]?\\d|2[0-3]):([0-5]\\d)\\b").matcher(suffix);
    return m.find() ? String.format(Locale.ROOT, "%02d:%s", Integer.parseInt(m.group(1)), m.group(2)) : "";
  }

  private void add(String heading, String label, String category, LocalDate date, LocalDate end,
      String startTime, String endTime, int page, String evidence, String series,
      Map<String,Map<String,String>> events, List<String> issues, String issue) {
    String subject = heading.equals("University exams") ? label : heading + " · " + label;
    String kind = category.equals("Exam") ? "exam"
        : !label.toLowerCase(Locale.ROOT).contains("opens")
            && Set.of("Registration", "Submission", "Application", "Confirmation").contains(category) ? "deadline" : "date";
    // Tracker exams lack paper codes, so use the named action as their identity.
    String key = series + "|tracker|" + subject.toUpperCase(Locale.ROOT);
    var event = new LinkedHashMap<String,String>();
    event.put("subject", subject); event.put("kind", kind); event.put("category", category);
    event.put("action", subject); event.put("eventKey", key); event.put("date", date == null ? "" : date.toString());
    event.put("sourcePage", Integer.toString(page)); event.put("evidence", evidence.substring(0, Math.min(4000, evidence.length())));
    if (end != null) { event.put("startDate", date == null ? "" : date.toString()); event.put("date", end.toString()); }
    if (!startTime.isEmpty()) event.put("startTime", startTime);
    if (!endTime.isEmpty()) event.put("endTime", endTime);
    if (!issue.isEmpty() || date == null) {
      event.put("reviewIssue", issue.isEmpty() ? "Year or date uncertain" : issue);
      issues.add("Page " + page + ": " + subject + " needs review.");
    }
    var old = events.putIfAbsent(key, event);
    if (old != null && !Objects.equals(old.get("date"), event.get("date"))) {
      old.put("reviewIssue", "Conflicting schedules"); old.put("date", "");
      old.remove("startDate");
      issues.add("Page " + page + ": conflicting " + subject);
    }
  }
}
