package com.noticelens.extraction;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public class AcademicDetailDetector {
  private static final String LABEL = "course(?:\\h+(?:code|name|title))?|semester|department|branch|category";
  private static final Pattern FIELD = Pattern.compile("(?im)^\\h*(" + LABEL + ")\\h*[:–-]\\h*([^\\r\\n]+)");

  public record AcademicDetail(String label, String value) {}

  public List<AcademicDetail> detect(String text) {
    var details = new LinkedHashSet<AcademicDetail>();
    var match = FIELD.matcher(text);
    while (details.size() < 20 && match.find()) {
      String value = match.group(2).strip().replaceAll("\\h+", " ");
      if (value.isEmpty() || value.length() > 160) continue;
      String label = match.group(1).replaceAll("\\h+", " ").toLowerCase(Locale.ROOT);
      label = Character.toUpperCase(label.charAt(0)) + label.substring(1);
      details.add(new AcademicDetail(label, value));
    }
    return List.copyOf(details);
  }
}
