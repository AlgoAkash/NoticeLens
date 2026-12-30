package com.noticelens.extraction;

import java.util.*;
import java.util.regex.*;

/** Labelled campus milestones. Unlabelled prose is never promoted to a deadline. */
public class GeneralNoticeExtractor {
  private static final Pattern LABEL = Pattern.compile("(?i)^([A-Z][A-Z0-9 ,()/-]{1,85}?)(?:\\s*:\\s*|\\s+(?=closes?\\b|planned for\\b|published on\\b))(.+)$");
  private static final Pattern ACTION = Pattern.compile("(?i)\\b(registration|applications?|submission|assessment|interviews?|verification|fee|list|review|workshop|session|talk|trials?|collection|return|allotment|orientation|appointment|form|expression of interest)\\b");
  private static final Pattern BRANCH = Pattern.compile("(?i)\\b(CSIT|CSE|ECE|EEE|EE|IT|ME|CE|CH|FT|BT-[A-Z0-9-]+)\\b");
  private static final Pattern SEM = Pattern.compile("(?i)\\bsem(?:ester)?s?\\s+([1-8](?:\\s*(?:,\\s*(?:and\\s+)?|and\\s+|or\\s+)[1-8])*)");
  private static final Pattern TIME = Pattern.compile("(?i)\\b([01]?\\d|2[0-3]):([0-5]\\d)\\b");
  private static final Pattern CONT = Pattern.compile("(?i)^(?:deadline|session|date|cutoff)\\s*:\\s*(.+)$");
  private static final Pattern VENUE = Pattern.compile("(?i)^(assessment|interviews?|verification)\\s*:\\s*(.+)$");
  private static final Pattern EXTENSION = Pattern.compile("(?i)\\bonly the (.+?) (?:cutoff|deadline) is extended from ");
  private final NoticeDateDetector dates = new NoticeDateDetector();

  public StructuredNoticeEventExtractor.Result extract(PdfTextExtractor.Document doc, String series) {
    var byKey = new LinkedHashMap<String,Map<String,String>>();
    var issues = new ArrayList<String>();
    boolean dayFirst = doc.text().toUpperCase(Locale.ROOT).contains("DD/MM/YYYY");
    var period = dates.period(doc.text());
    String eligibility = "", globalBranch = "", globalSemester = "", globalAudience = "";
    for (String line : doc.text().split("\\R")) {
      if (line.matches("(?i).*(minimum CGPA|existing hostel residents|only eligible applicants).*")) eligibility = line.strip();
      if (line.matches("(?i)^all branches,?\\s+semesters?\\s+.*")) {
        Matcher global = SEM.matcher(line);
        if (global.find()) { globalBranch = "ALL"; globalSemester = semesters(global.group(1)); globalAudience = line.strip(); }
      }
    }
    for (var page : doc.pages()) {
      String branch = globalBranch, semester = globalSemester, audience = globalAudience + " " + eligibility, pending = "";
      var venues = new HashMap<String,String>();
      for (String raw : page.lines()) {
        for (String sentence : raw.strip().split("\\.\\s+")) {
          Matcher v = VENUE.matcher(sentence);
          if (v.matches() && dates.matches(sentence, dayFirst, period).isEmpty())
            venues.put(v.group(1).toLowerCase(Locale.ROOT), v.group(2).strip());
        }
      }
      for (int lineIndex = 0; lineIndex < page.lines().size(); lineIndex++) {
        String line = page.lines().get(lineIndex).strip();
        if (EXTENSION.matcher(line).find() && line.endsWith("to") && lineIndex + 1 < page.lines().size())
          line += " " + page.lines().get(++lineIndex).strip();
        if (line.matches("(?i)^Open to all departments\\..*")) {
          branch = "ALL"; audience = "Open to all departments.";
          line = line.substring(line.indexOf('.') + 1).strip();
        }
        if (line.matches("(?i).*(?:issued:|published:|ref:|synthetic|background|reference period).*")) continue;
        Matcher sem = SEM.matcher(line);
        if (sem.find() && !line.contains(":") && (line.length() < 95 || line.matches("(?i)all branches.*"))) {
          semester = semesters(sem.group(1));
          var branches = new LinkedHashSet<String>();
          String scope = line.split(";")[0].replaceFirst("(?i)\\.\\s*Minimum.*", "");
          Matcher bm = BRANCH.matcher(scope);
          while (bm.find()) branches.add(bm.group(1).toUpperCase(Locale.ROOT));
          branch = line.toLowerCase(Locale.ROOT).contains("all branches") ? "ALL" : String.join(",", branches);
          audience = line + (eligibility.isEmpty() ? "" : " · " + eligibility);
          pending = "";
          if (dates.matches(line, dayFirst, period).isEmpty()) continue;
        }
        if (line.matches("(?i).*(?:open to all departments|all students).*")) {
          branch = "ALL"; audience = line; continue;
        }
        var found = dates.matches(line, dayFirst, period);
        if (found.isEmpty() && line.matches("(?i)^(?:Expression of interest closes .+working days.*|Interviews will be announced separately.*)")) {
          String title = line.toLowerCase(Locale.ROOT).startsWith("interviews") ? "Interviews" : "Expression of interest";
          var flagged = new LinkedHashMap<String,String>();
          flagged.put("subject", title); flagged.put("kind", "deadline"); flagged.put("category", category(title));
          flagged.put("branch", branch); flagged.put("semester", semester); flagged.put("eligibility", audience);
          flagged.put("sourcePage", Integer.toString(page.number())); flagged.put("evidence", line);
          flagged.put("action", title); flagged.put("date", ""); flagged.put("reviewIssue", "Date not specified or requires a working-day calendar");
          String key = StructuredNoticeEventExtractor.key(series, "deadline", branch, semester, "", "", title);
          flagged.put("eventKey", key); byKey.put(key, flagged);
          issues.add("Page " + page.number() + ": " + title + " needs a confirmed date.");
          continue;
        }
        Matcher label = LABEL.matcher(line), continuation = CONT.matcher(line);
        String title = "", evidence = line;
        Matcher extension = EXTENSION.matcher(line);
        if (continuation.matches() && !pending.isEmpty() && !found.isEmpty()) {
          title = pending; evidence = pending + "\n" + line;
        } else if (!found.isEmpty() && found.get(0).start() == 0
            && line.substring(found.get(0).end()).matches("^\\s*(?:\\||[–—])\\s*.+")) {
          String tail = line.substring(found.get(0).end()).replaceFirst("^\\s*(?:\\||[–—])\\s*", "");
          String candidate = tail.split("\\s*\\|\\s*")[0].strip();
          if (ACTION.matcher(candidate).find()) title = candidate;
          else continue;
        } else if (extension.find() && found.size() == 2) {
          title = extension.group(1).strip();
        } else if (line.matches("(?i)^All branches,?\\s+semester\\s+\\d+\\.\\s*Return borrowed books by.*") && !found.isEmpty()) {
          title = "Book return";
        } else if (label.matches() && ACTION.matcher(label.group(1)).find()) {
          title = label.group(1).strip();
          if (found.isEmpty()) { pending = title; continue; }
        } else if (found.isEmpty() && line.length() < 85 && ACTION.matcher(line).find()
            && !line.contains(":") && !line.contains(".")) {
          pending = line; continue;
        } else {
          pending = ""; continue;
        }
        pending = "";
        if (found.isEmpty()) continue;
        // A stated extension identifies the new cutoff explicitly.
        if (found.size() == 2 && line.matches("(?i).*\\bextended from\\b.*\\bto\\b.*"))
          found = List.of(found.get(1));
        String category = category(title);
        var event = new LinkedHashMap<String,String>();
        event.put("subject", title); event.put("kind", "deadline"); event.put("category", category);
        event.put("branch", branch); event.put("semester", semester); event.put("eligibility", audience);
        event.put("sourcePage", Integer.toString(page.number())); event.put("evidence", evidence);
        String action = title.replaceFirst("(?i)\\s+(?:closes?|deadline|cutoff)$", "").strip();
        action = action.replaceFirst("(?i)\\bapplications$","application");
        event.put("action", action);
        event.put("eventKey", StructuredNoticeEventExtractor.key(series, "deadline", branch, semester, "", "", action));
        String issue = found.size() != 1 ? "Conflicting dates" : found.get(0).issue();
        event.put("date", issue == null ? found.get(0).date() : "");
        Matcher tm = TIME.matcher(line);
        var times = new ArrayList<String>();
        while (tm.find()) times.add(String.format(Locale.ROOT, "%02d:%s", Integer.parseInt(tm.group(1)), tm.group(2)));
        if (times.size() > 2) issue = "Conflicting times";
        if (!times.isEmpty()) event.put("startTime", times.get(0));
        if (times.size() == 2) event.put("endTime", times.get(1));
        for (var entry : venues.entrySet())
          if (title.toLowerCase(Locale.ROOT).contains(entry.getKey().replaceFirst("s$", ""))) event.put("venue", entry.getValue());
        String key = event.get("eventKey");
        var previous = byKey.get(key);
        if (previous != null) {
          if (!Objects.equals(previous.get("date"), event.get("date")) ||
              !Objects.equals(previous.get("startTime"), event.get("startTime")) ||
              !Objects.equals(previous.get("endTime"), event.get("endTime"))) {
            previous.put("date", ""); previous.put("reviewIssue", "Conflicting dates or times");
            previous.put("evidence", (previous.get("evidence") + "\n" + evidence).substring(0,
                Math.min(4000, (previous.get("evidence") + "\n" + evidence).length())));
            issues.add("Page " + page.number() + ": conflicting " + title);
          }
          continue;
        }
        if (issue != null) { event.put("reviewIssue", issue); issues.add("Page " + page.number() + ": " + issue); }
        byKey.put(key, event);
      }
    }
    return new StructuredNoticeEventExtractor.Result(series, List.copyOf(byKey.values()), issues);
  }

  private String semesters(String value) {
    return value.replaceAll("(?i)\\s*(?:and|or)\\s*", ",").replaceAll("\\s", "").replaceAll(",+", ",");
  }

  private String category(String title) {
    String t = title.toLowerCase(Locale.ROOT);
    if (t.contains("fee") || t.contains("payment")) return "Fees";
    if (t.contains("trials")) return "Sports";
    if (t.contains("scholarship") || t.contains("applications")) return "Application";
    if (t.contains("interview") || t.contains("assessment")) return "Placement";
    if (t.contains("workshop") || t.contains("session") || t.contains("talk")) return "Session";
    return "Campus deadline";
  }
}
