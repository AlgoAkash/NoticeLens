package com.noticelens.extraction;

import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Comparator;
import java.util.regex.Pattern;

public class NoticeDateDetector {
  static final String MONTH = "(?:January|February|March|April|May|June|July|August|September|October|November|December|Jan|Feb|Mar|Apr|Jun|Jul|Aug|Sep|Oct|Nov|Dec)";
  static final Pattern DATE = Pattern.compile("\\b(?:\\d{4}-\\d{2}-\\d{2}|"+ MONTH +"\\s+\\d{1,2},?\\s+\\d{4}|\\d{1,2}\\s+"+ MONTH +",?\\s+\\d{4}|\\d{1,2}/\\d{1,2}/\\d{4})\\b", Pattern.CASE_INSENSITIVE);
  private static final Pattern DEADLINE = Pattern.compile("(?i)\\b(deadline|due|closes?|last date|submit by|apply by|no later than)\\b");
  private static final List<DateTimeFormatter> FORMATS = List.of(DateTimeFormatter.ISO_LOCAL_DATE,
      format("MMMM d[,] uuuu"), format("d MMMM[,] uuuu"), format("MMM d[,] uuuu"),
      format("d MMM[,] uuuu"), format("d/M/uuuu"));
  public record DetectedDate(String date, boolean deadline) {}
  public record Match(String raw, String date, String issue, int start, int end) {}
  public record Period(YearMonth first, YearMonth last) {}
  private static final Pattern PERIOD = Pattern.compile("(?i)\\b(" + MONTH + ")\\s+(20\\d{2})\\s*[–—-]\\s*(" + MONTH + ")\\s+(20\\d{2})\\b");
  private static final Pattern YEARLESS = Pattern.compile("(?i)\\b(?:(\\d{1,2})\\s+(" + MONTH + ")|(" + MONTH + ")\\s+(\\d{1,2}))(?![\\d])\\b");

  /** Only infer years inside an explicitly stated, bounded document period. */
  public Period period(String text) {
    var m = PERIOD.matcher(text);
    if (!m.find()) return null;
    try {
      var first = YearMonth.of(Integer.parseInt(m.group(2)), month(m.group(1)));
      var last = YearMonth.of(Integer.parseInt(m.group(4)), month(m.group(3)));
      return last.isBefore(first) || last.getYear() - first.getYear() > 1 ? null : new Period(first, last);
    } catch (RuntimeException ex) { return null; }
  }
  private Month month(String name) {
    for (var m : Month.values()) if (m.name().toLowerCase(Locale.ROOT).startsWith(name.toLowerCase(Locale.ROOT))) return m;
    throw new IllegalArgumentException("Invalid month");
  }
  public List<Match> matches(String line, boolean explicitDayFirst, Period period) {
    var result = new ArrayList<>(matches(line, explicitDayFirst));
    if (period == null) return result;
    var m = YEARLESS.matcher(line);
    while (m.find()) {
      int start = m.start(), end = m.end();
      if (result.stream().anyMatch(r -> start < r.end() && end > r.start())) continue;
      var candidates = new ArrayList<LocalDate>();
      try {
        int day = Integer.parseInt(m.group(1) != null ? m.group(1) : m.group(4));
        Month month = month(m.group(2) != null ? m.group(2) : m.group(3));
        for (int year = period.first().getYear(); year <= period.last().getYear(); year++) {
          try {
            var date = LocalDate.of(year, month, day);
            var ym = YearMonth.from(date);
            if (!ym.isBefore(period.first()) && !ym.isAfter(period.last())) candidates.add(date);
          } catch (java.time.DateTimeException ignored) {}
        }
      } catch (RuntimeException ignored) {}
      result.add(new Match(m.group(), candidates.size() == 1 ? candidates.get(0).toString() : "",
          candidates.size() == 1 ? null : "Year or date uncertain", start, end));
    }
    result.sort(Comparator.comparingInt(Match::start));
    return result;
  }

  public List<Match> matches(String line, boolean explicitDayFirst) {
    var result = new ArrayList<Match>();
    var m = DATE.matcher(line);
    while (m.find()) {
      String raw = m.group().replaceAll("\\h+", " ");
      String issue = null;
      if (raw.contains("/") && !explicitDayFirst) {
        int first = Integer.parseInt(raw.split("/")[0]);
        if (first <= 12) issue = "Ambiguous numeric date";
      }
      LocalDate date = null;
      if (issue == null) {
        for (var format : FORMATS) {
          try { date = LocalDate.parse(raw, format); break; }
          catch (DateTimeParseException ignored) {}
        }
        if (date == null) issue = "Invalid date";
      }
      result.add(new Match(raw, date == null ? "" : date.toString(), issue, m.start(), m.end()));
    }
    return result;
  }

  // Compatibility endpoint for older clients. Structured extraction uses matches().
  public List<DetectedDate> detect(String text) {
    var result = new ArrayList<DetectedDate>();
    boolean dayFirst = text.toUpperCase(Locale.ROOT).contains("DD/MM/YYYY");
    for (String line : text.split("[\\r\\n!?;]+|(?<=\\.)\\s+")) {
      for (var m : matches(line, dayFirst)) {
        if (m.issue() == null) result.add(new DetectedDate(m.date(), DEADLINE.matcher(line.substring(0, m.start())).find()));
      }
    }
    return result;
  }
  private static DateTimeFormatter format(String pattern) {
    return new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pattern)
        .toFormatter(Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT);
  }
}
