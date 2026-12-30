package com.noticelens.service;

import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.apache.pdfbox.Loader;
import com.noticelens.config.PdfProcessingProperties;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

@Service
public class DocumentLibraryService {
    private static final int MAX_BYTES = 10 * 1024 * 1024;
    private final JdbcTemplate jdbc;
    private final PdfProcessingProperties limits;

    public DocumentLibraryService(JdbcTemplate jdbc,
            PdfProcessingProperties limits) {
        this.jdbc = jdbc;
        this.limits = limits;
    }

    public record Version(UUID seriesId, int versionNumber,
            UUID pdfId, String filename, String sha256, int sizeBytes) {}

    public record Registration(Version version, boolean duplicate) {}

    private String hash(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private void validatePdf(byte[] bytes) throws IOException {
        if (bytes == null || bytes.length < 5 || bytes.length > MAX_BYTES
                || !new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")) {
            throw new IllegalArgumentException("Choose a valid PDF up to 10 MB.");
        }
        try (var pdf = Loader.loadPDF(bytes)) {
            if (pdf.getNumberOfPages() < 1 || pdf.getNumberOfPages() > limits.maxPages()) {
                throw new IllegalArgumentException("PDF page limit exceeded.");
            }
        }
    }

    private String filename(String original) {
        String name = Objects.toString(original, "").replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).strip();
        if (name.isEmpty() || name.length() > 255
                || name.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Invalid filename.");
        }
        return name;
    }
        @Transactional(rollbackFor = Exception.class)
    public Registration register(UUID seriesId, String title,
            String originalFilename, byte[] bytes) throws IOException {
        if (seriesId == null || title == null || title.isBlank()
                || title.length() > 300) {
            throw new IllegalArgumentException("Invalid document series.");
        }
        String name = filename(originalFilename);
        validatePdf(bytes);
        String sha = hash(bytes);

        jdbc.update("""
            INSERT INTO document_series (id, title) VALUES (?, ?)
            ON CONFLICT (id) DO NOTHING
            """, seriesId, title.strip());

        jdbc.queryForObject("SELECT id FROM document_series WHERE id = ? FOR UPDATE",
                UUID.class, seriesId);

        jdbc.update("""
            INSERT INTO document_pdf (id, sha256, content, size_bytes)
            VALUES (?, ?, ?, ?) ON CONFLICT (sha256) DO NOTHING
            """, UUID.randomUUID(), sha, bytes, bytes.length);

        UUID pdfId = jdbc.queryForObject(
            "SELECT id FROM document_pdf WHERE sha256 = ?", UUID.class, sha);

        var existing = history(seriesId).stream()
                .filter(v -> v.pdfId().equals(pdfId)).findFirst();
        if (existing.isPresent()) {
            return new Registration(existing.get(), true);
        }

        int next = jdbc.queryForObject("""
            SELECT COALESCE(MAX(version_number), 0) + 1
            FROM document_version WHERE series_id = ?
            """, Integer.class, seriesId);

        jdbc.update("""
            INSERT INTO document_version
                (series_id, version_number, pdf_id, source_filename)
            VALUES (?, ?, ?, ?)
            """, seriesId, next, pdfId, name);

        return new Registration(new Version(seriesId, next,
                pdfId, name, sha, bytes.length), false);
    }

    @Transactional(readOnly = true)
    public List<Version> history(UUID seriesId) {
        return jdbc.query("""
            SELECT v.series_id, v.version_number, v.pdf_id,
                   v.source_filename, p.sha256, p.size_bytes
            FROM document_version v JOIN document_pdf p ON p.id = v.pdf_id
            WHERE v.series_id = ? ORDER BY v.version_number
            """, (rs, row) -> new Version(
                rs.getObject("series_id", UUID.class),
                rs.getInt("version_number"),
                rs.getObject("pdf_id", UUID.class),
                rs.getString("source_filename"),
                rs.getString("sha256"), rs.getInt("size_bytes")), seriesId);
    }

    @Transactional(readOnly = true)
    public Optional<byte[]> readPdf(UUID seriesId, int version) {
        return jdbc.query("""
            SELECT p.content FROM document_pdf p
            JOIN document_version v ON v.pdf_id = p.id
            WHERE v.series_id = ? AND v.version_number = ?
            """, (rs, row) -> rs.getBytes("content"), seriesId, version)
                .stream().findFirst();
    }
}