package com.noticelens.service;

import com.noticelens.controller.ReviewedNoticeController.Notice;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import tools.jackson.databind.ObjectMapper;
import java.util.*;

@Service
public class ReviewedDocumentLibraryService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public ReviewedDocumentLibraryService(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    public record Document(int revision, String sourcePdfId,
        String sourceUrl, boolean current) {}

    public List<Document> history(UUID id) {
        return jdbc.query("""
            WITH sources AS (
                SELECT revision_number AS revision,
                    payload->>'sourcePdfId' AS hash, false AS current
                FROM notice_revision WHERE notice_id = ?
                UNION ALL
                SELECT COALESCE((SELECT max(revision_number)
                    FROM notice_revision WHERE notice_id = n.id), 1),
                    n.payload->>'sourcePdfId', true
                FROM reviewed_notice n WHERE n.id = ?
            )
            SELECT min(s.revision) AS revision, s.hash,
                   bool_or(s.current) AS current
            FROM sources s
            JOIN notice_source_pdf p ON p.sha256 = s.hash
            GROUP BY s.hash
            ORDER BY min(s.revision), s.hash
            """, (r, i) -> new Document(r.getInt("revision"),
                r.getString("hash"), "/api/notices/source-pdf/" + r.getString("hash"),
                r.getBoolean("current")), id, id);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Notice> findDuplicate(UUID requestedId, String hash) throws Exception {
        if (hash == null) return Optional.empty();
        if (!hash.matches("[a-f0-9]{64}"))
            throw new IllegalArgumentException("Invalid PDF hash");

        jdbc.queryForObject("SELECT pg_advisory_xact_lock(hashtext(?))::text",
            String.class, hash);
        var rows = jdbc.queryForList("""
            SELECT n.payload::text FROM reviewed_notice n
            WHERE (n.payload->>'sourcePdfId' = ? AND n.id <> ?)
            OR EXISTS (
                SELECT 1 FROM notice_revision r
                WHERE r.notice_id = n.id
                AND r.payload->>'sourcePdfId' = ?
                AND (n.id <> ? OR n.payload->>'sourcePdfId' IS DISTINCT FROM ?)
            )
            ORDER BY n.created_at, n.id LIMIT 1
            """, String.class, hash, requestedId, hash, requestedId, hash);
        if (rows.isEmpty()) return Optional.empty();
        return Optional.of(mapper.readValue(rows.getFirst(), Notice.class));
    }
}