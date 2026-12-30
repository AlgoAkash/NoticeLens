-- Prepare the existing relational tables for an optional projection of reviewed JSONB.
-- Keep the canonical reviewed notices and version history unchanged.
ALTER TABLE notices
    ALTER COLUMN title TYPE VARCHAR(300),
    ALTER COLUMN published_on DROP NOT NULL,
    ALTER COLUMN source_sha256 DROP NOT NULL,
    ALTER COLUMN source_filename DROP NOT NULL,
    ADD COLUMN source_reference TEXT,
    ADD COLUMN reviewed_notice_id UUID,
    ADD COLUMN reviewed_revision_number INTEGER,
    ADD CONSTRAINT ck_notices_reviewed_revision_pair CHECK (
        (reviewed_notice_id IS NULL AND reviewed_revision_number IS NULL) OR
        (reviewed_notice_id IS NOT NULL AND reviewed_revision_number IS NOT NULL
            AND reviewed_revision_number > 0)
    ),
    ADD CONSTRAINT uq_notices_reviewed_revision UNIQUE (reviewed_notice_id, reviewed_revision_number),
    ADD CONSTRAINT fk_notices_reviewed_revision
        FOREIGN KEY (reviewed_notice_id, reviewed_revision_number)
        REFERENCES notice_revision (notice_id, revision_number);

ALTER TABLE deadlines
    ADD COLUMN canonical_event_key TEXT,
    ADD COLUMN subject TEXT,
    ADD COLUMN paper_code TEXT,
    ADD COLUMN event_kind VARCHAR(20),
    ADD COLUMN exam_type TEXT,
    ADD COLUMN reporting_time TIME,
    ADD COLUMN start_time TIME,
    ADD COLUMN end_time TIME,
    ADD COLUMN venue TEXT;
