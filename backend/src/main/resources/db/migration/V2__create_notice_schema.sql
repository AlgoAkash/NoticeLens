CREATE TABLE student_categories (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    branch VARCHAR(50) NOT NULL,
    semester SMALLINT NOT NULL CHECK (semester BETWEEN 1 AND 8),
    category VARCHAR(100) NOT NULL,
    UNIQUE (branch, semester, category)
);

CREATE TABLE notices (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    notice_ref VARCHAR(150) NOT NULL UNIQUE,
    title VARCHAR(255) NOT NULL,
    source_filename TEXT NOT NULL,
    source_sha256 CHAR(64) NOT NULL UNIQUE,
    published_on DATE NOT NULL,
    extracted_text TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE deadlines (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    notice_id BIGINT NOT NULL REFERENCES notices(id),
    student_category_id BIGINT NOT NULL REFERENCES student_categories(id),
    event_key VARCHAR(150) NOT NULL,
    deadline_date DATE NOT NULL,
    source_page INTEGER CHECK (source_page > 0),
    status VARCHAR(20) NOT NULL DEFAULT 'NEEDS_REVIEW'
        CHECK (status IN ('ACTIVE', 'SUPERSEDED', 'NEEDS_REVIEW')),
    decision_reason TEXT,
    UNIQUE (notice_id, student_category_id, event_key)
);

CREATE TABLE notice_revisions (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    old_deadline_id BIGINT NOT NULL REFERENCES deadlines(id),
    new_deadline_id BIGINT NOT NULL UNIQUE REFERENCES deadlines(id),
    reason TEXT NOT NULL,
    revised_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (old_deadline_id <> new_deadline_id),
    UNIQUE (old_deadline_id)
);

CREATE UNIQUE INDEX uq_active_deadline
    ON deadlines (event_key, student_category_id)
    WHERE status = 'ACTIVE';

CREATE INDEX idx_deadline_date ON deadlines (deadline_date);
CREATE INDEX idx_deadline_category ON deadlines (student_category_id);