package com.noticelens.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("noticelens.ocr")
public record OcrProperties(
    @DefaultValue("true") boolean enabled,
    @DefaultValue("tesseract") String executable,
    @DefaultValue("eng") String language,
    @DefaultValue("180") int dpi,
    @DefaultValue("30") int maxPages,
    @DefaultValue("30") int timeoutSeconds,
    @DefaultValue("12000000") int maxPixels) {
  public OcrProperties {
    if (executable == null || executable.isBlank() || language == null ||
        !language.matches("[a-zA-Z0-9_]+(?:\\+[a-zA-Z0-9_]+)*") ||
        dpi < 72 || dpi > 400 || maxPages < 1 || timeoutSeconds < 1 || maxPixels < 10000)
      throw new IllegalArgumentException("Invalid OCR configuration.");
  }
  public static OcrProperties defaults() {
    return new OcrProperties(true, "tesseract", "eng", 180, 30, 30, 12000000);
  }
}
