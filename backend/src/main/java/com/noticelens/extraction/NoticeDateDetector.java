package com.noticelens.extraction;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public class NoticeDateDetector {
  private static final String MONTH = "(?:January|February|March|April|May|June|July|August|September|October|November|December)";
  private static final String ISO = "[0-9]{4}-[0-9]{2}-[0-9]{2}";
  private static final String DAY = "[0-9]{1,2}";
  private static final String YEAR = "[0-9]{4}";
  private static final String MONTH_FIRST = MONTH + " " + DAY + ",? " + YEAR;
  private static final String DAY_FIRST = DAY + " " + MONTH + " " + YEAR;
  private static final Pattern DATE = Pattern.compile("\\b(?:" + ISO + "|" + MONTH_FIRST + "|" + DAY_FIRST + ")\\b", Pattern.CASE_INSENSITIVE);
  private static final Pattern DEADLINE = Pattern.compile("(?i)\\b(deadline|due|closes?|last date|submit by|apply by|no later than)\\b");
  private static final Pattern AFTER_DATE = Pattern.compile("(?i)^\\s+(?:is\\s+)?(?:the\\s+)?(?:deadline|due date)\\b");
  private static final List<DateTimeFormatter> FORMATS = List.of(DateTimeFormatter.ISO_LOCAL_DATE, format("MMMM d[,] uuuu"), format("d MMMM uuuu"));

  public record DetectedDate(String date, boolean deadline) {}

  public List<DetectedDate> detect(String text) {
    var dates = new LinkedHashMap<LocalDate, Boolean>();
    for (String sentence : text.replaceAll("\\s+", " ").split("[.!?;]")) {
      var match = DATE.matcher(sentence);
      int previousEnd = 0;
      while (match.find()) {
        LocalDate date = parse(match.group());
        String before = sentence.substring(previousEnd, match.start());
        String after = sentence.substring(match.end(), Math.min(sentence.length(), match.end() + 40));
        boolean deadline = DEADLINE.matcher(before).find() || AFTER_DATE.matcher(after).find();
        if (date != null) dates.merge(date, deadline, Boolean::logicalOr);
        previousEnd = match.end();
      }
    }
    return dates.entrySet().stream().limit(100)
    .map(entry -> new DetectedDate(entry.getKey().toString(), entry.getValue())).toList();
  }

  private static LocalDate parse(String value) {
    for (DateTimeFormatter format : FORMATS) {
      try {
        return LocalDate.parse(value, format);
      } catch (DateTimeParseException ignored) {
        // Try the next supported date format.
      }
    }
    return null;
  }

  private static DateTimeFormatter format(String pattern) {
    return new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pattern)
    .toFormatter(Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT);
  }
}
