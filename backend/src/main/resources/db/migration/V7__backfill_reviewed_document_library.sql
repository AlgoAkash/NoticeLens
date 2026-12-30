INSERT INTO document_pdf (id, sha256, content, size_bytes)
SELECT gen_random_uuid(), sha256, content, octet_length(content)
FROM notice_source_pdf
ON CONFLICT (sha256) DO NOTHING;

WITH candidates AS (
    SELECT DISTINCT ON (r.notice_id, p.sha256)
        r.notice_id, p.id AS pdf_id, r.revision_number,
        left(coalesce(r.payload->>'title', 'Campus notice'), 300) AS title
    FROM notice_revision r
    JOIN document_pdf p ON p.sha256 = r.payload->>'sourcePdfId'
    ORDER BY r.notice_id, p.sha256, r.revision_number
), new_series AS (
    INSERT INTO document_series (id, title)
    SELECT DISTINCT ON (notice_id) notice_id, title
    FROM candidates ORDER BY notice_id, revision_number DESC
    ON CONFLICT (id) DO NOTHING
    RETURNING id
), versions AS (
    SELECT c.*, row_number() OVER (PARTITION BY c.notice_id ORDER BY c.revision_number)::integer AS version
    FROM candidates c JOIN new_series s ON s.id = c.notice_id
)
INSERT INTO document_version (series_id, version_number, pdf_id, source_filename)
SELECT notice_id, version, pdf_id, 'source-' || version || '.pdf' FROM versions;
