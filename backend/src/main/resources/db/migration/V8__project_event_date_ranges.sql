ALTER TABLE deadlines ADD COLUMN start_date DATE;

UPDATE deadlines d
SET start_date = CASE
    WHEN pg_input_is_valid(e.value->>'startDate', 'date')
      THEN CASE WHEN (e.value->>'startDate')::date <= d.deadline_date
        THEN (e.value->>'startDate')::date ELSE NULL END
    ELSE NULL
  END
FROM notices n
JOIN notice_revision r ON r.notice_id = n.reviewed_notice_id
  AND r.revision_number = n.reviewed_revision_number
CROSS JOIN LATERAL jsonb_array_elements(r.payload->'events') AS e(value)
WHERE d.notice_id = n.id
  AND d.canonical_event_key = e.value->>'eventKey'
  AND (e.value->>'startDate') ~ '^\d{4}-\d{2}-\d{2}$';

ALTER TABLE deadlines ADD CONSTRAINT ck_deadline_date_range
  CHECK (start_date IS NULL OR start_date <= deadline_date);
