-- Event-identical saves may update reviewed_notice without creating a revision.
-- Preserve the current PDF as well as every PDF still referenced by revisions.
INSERT INTO document_pdf (id, sha256, content, size_bytes)
SELECT gen_random_uuid(), sha256, content, octet_length(content)
FROM notice_source_pdf
ON CONFLICT (sha256) DO NOTHING;

WITH notices_with_pdfs AS (
    SELECT n.id
    FROM reviewed_notice n
    JOIN document_pdf p ON p.sha256 = n.payload->>'sourcePdfId'
    UNION
    SELECT r.notice_id
    FROM notice_revision r
    JOIN document_pdf p ON p.sha256 = r.payload->>'sourcePdfId'
)
INSERT INTO document_series (id, title)
SELECT n.id, left(coalesce(nullif(n.payload->>'title', ''), 'Campus notice'), 300)
FROM reviewed_notice n JOIN notices_with_pdfs p ON p.id = n.id
ON CONFLICT (id) DO NOTHING;

WITH sources AS (
    SELECT r.notice_id, p.id AS pdf_id, r.revision_number::bigint AS position
    FROM notice_revision r
    JOIN document_pdf p ON p.sha256 = r.payload->>'sourcePdfId'
    UNION ALL
    SELECT n.id, p.id, 2147483648::bigint
    FROM reviewed_notice n
    JOIN document_pdf p ON p.sha256 = n.payload->>'sourcePdfId'
), missing AS (
    SELECT s.notice_id, s.pdf_id, min(s.position) AS first_position
    FROM sources s
    WHERE NOT EXISTS (
        SELECT 1 FROM document_version v
        WHERE v.series_id = s.notice_id AND v.pdf_id = s.pdf_id
    )
    GROUP BY s.notice_id, s.pdf_id
), numbered AS (
    SELECT m.*, coalesce((
        SELECT max(v.version_number) FROM document_version v
        WHERE v.series_id = m.notice_id
    ), 0) + row_number() OVER (
        PARTITION BY m.notice_id ORDER BY m.first_position, m.pdf_id
    ) AS version
    FROM missing m
)
INSERT INTO document_version (series_id, version_number, pdf_id, source_filename)
SELECT notice_id, version::integer, pdf_id, 'source-' || version || '.pdf'
FROM numbered
ON CONFLICT (series_id, pdf_id) DO NOTHING;
