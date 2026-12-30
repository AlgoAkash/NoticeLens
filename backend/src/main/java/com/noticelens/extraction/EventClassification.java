package com.noticelens.extraction;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class EventClassification {
  private EventClassification() {}

  public static String classify(Map<String, String> event) {
    String kind = event.getOrDefault("kind", "").toLowerCase(Locale.ROOT);
    String category = event.getOrDefault("category", "").toLowerCase(Locale.ROOT);
    String title = event.getOrDefault("subject", "").toLowerCase(Locale.ROOT);
    if (kind.equals("exam") || category.equals("exam")) return "Exam";
    if (kind.equals("deadline")) return "Deadline";
    if (category.contains("interview") || title.matches(".*\\binterview\\b.*")) return "Interview";
    if (title.matches(".*\\b(workshop)\\b.*") || category.contains("workshop")) return "Workshop";
    if (kind.equals("date") && (category.matches(".*(session|scheduled|sports|finale|assessment|review).*")
        || title.matches(".*\\b(demo|session|orientation|webinar|talk|fair|exhibit|trials|assessment)\\b.*"))) return "Scheduled";
    if (kind.equals("date")) return "Other";
    if (category.matches(".*(deadline|submission|application).*")) return "Deadline";
    return "Other";
  }

  public static Map<String, String> enrich(Map<String, String> event) {
    var result = new LinkedHashMap<>(event);
    result.put("eventClass", classify(event));
    return result;
  }
}
