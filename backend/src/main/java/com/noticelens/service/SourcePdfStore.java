package com.noticelens.service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class SourcePdfStore {
  private final JdbcTemplate jdbc;
  public SourcePdfStore(JdbcTemplate jdbc) { this.jdbc = jdbc; }

  public String save(byte[] bytes) {
    try {
      String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
      jdbc.update("INSERT INTO notice_source_pdf (sha256, content) VALUES (?, ?) ON CONFLICT DO NOTHING", hash, bytes);
      return hash;
    } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
  }

  public List<byte[]> find(String hash) {
    if (hash == null || !hash.matches("[a-f0-9]{64}")) return List.of();
    return jdbc.queryForList("SELECT content FROM notice_source_pdf WHERE sha256 = ?", byte[].class, hash);
  }
}
