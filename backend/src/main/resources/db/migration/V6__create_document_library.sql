CREATE TABLE document_pdf (
    id UUID PRIMARY KEY,
    sha256 VARCHAR(64) NOT NULL UNIQUE,
    content BYTEA NOT NULL,
    size_bytes INTEGER NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_document_hash CHECK (sha256 ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_document_size CHECK (
        size_bytes BETWEEN 5 AND 10485760
        AND size_bytes = octet_length(content)
    )
);

CREATE TABLE document_series (
    id UUID PRIMARY KEY,
    title VARCHAR(300) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE document_version (
    series_id UUID NOT NULL REFERENCES document_series(id),
    version_number INTEGER NOT NULL CHECK (version_number > 0),
    pdf_id UUID NOT NULL REFERENCES document_pdf(id),
    source_filename VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (series_id, version_number),
    UNIQUE (series_id, pdf_id)
);