package com.noticelens.controller;

import com.noticelens.service.SourcePdfStore;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SourcePdfController {
  private final SourcePdfStore store;
  public SourcePdfController(SourcePdfStore store) { this.store = store; }

  @GetMapping(path = "/api/notices/source-pdf/{hash}", produces = MediaType.APPLICATION_PDF_VALUE)
  public ResponseEntity<byte[]> preview(@PathVariable String hash) {
    var matches = store.find(hash);
    if (matches.isEmpty()) return ResponseEntity.notFound().build();
    return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
        .cacheControl(CacheControl.noStore()).header("X-Content-Type-Options", "nosniff").body(matches.get(0));
  }
}
