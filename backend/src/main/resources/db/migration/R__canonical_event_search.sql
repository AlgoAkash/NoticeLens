CREATE OR REPLACE VIEW normalized_active_events AS
WITH audiences AS (
    SELECT d.notice_id, d.event_key,
           jsonb_agg(DISTINCT jsonb_build_object(
               'branch', c.branch,
               'semester', c.semester,
               'category', c.category
           )) AS audiences
    FROM deadlines d
    JOIN student_categories c
        ON c.id = d.student_category_id
    WHERE d.status = 'ACTIVE'
      AND d.canonical_event_key IS NOT NULL
    GROUP BY d.notice_id, d.event_key
)
SELECT DISTINCT ON (d.notice_id, d.event_key)
    n.reviewed_notice_id AS notice_id,
    n.reviewed_revision_number AS revision,
    d.event_key AS event_id,
    d.canonical_event_key,
    d.subject, d.paper_code, d.event_kind,
    d.exam_type, d.deadline_date,
    d.reporting_time, d.start_time, d.end_time,
    d.venue, d.source_page, n.source_reference,
    a.audiences, d.start_date
FROM deadlines d
JOIN notices n ON n.id = d.notice_id
JOIN audiences a ON a.notice_id = d.notice_id
    AND a.event_key = d.event_key
WHERE d.status = 'ACTIVE'
  AND d.canonical_event_key IS NOT NULL
  AND n.reviewed_notice_id IS NOT NULL
ORDER BY d.notice_id, d.event_key, d.id;
