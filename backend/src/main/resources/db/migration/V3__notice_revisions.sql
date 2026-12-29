CREATE TABLE notice_revision (
  notice_id UUID NOT NULL REFERENCES reviewed_notice(id),
  revision_number INTEGER NOT NULL,
  payload JSONB NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (notice_id, revision_number)
);
INSERT INTO notice_revision (notice_id, revision_number, payload, created_at)
SELECT id, 1, payload, created_at FROM reviewed_notice;
