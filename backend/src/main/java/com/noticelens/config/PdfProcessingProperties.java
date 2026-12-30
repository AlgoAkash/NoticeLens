package com.noticelens.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("noticelens.pdf")
public record PdfProcessingProperties(
    @DefaultValue("150") int maxPages,
    @DefaultValue("10") int batchSize,
    @DefaultValue("600000") int maxTextCharacters) {
  public PdfProcessingProperties {
    if (maxPages < 1 || batchSize < 1 || maxTextCharacters < 1)
      throw new IllegalArgumentException("PDF limits must be positive.");
  }

  public static PdfProcessingProperties defaults() {
    return new PdfProcessingProperties(150, 10, 600000);
  }
}
