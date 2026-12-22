CREATE TABLE documents (
                           id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                           filename    VARCHAR(255) NOT NULL,
                           page_count  INT NOT NULL,
                           uploaded_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE chunks (
                        id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                        document_id BIGINT NOT NULL REFERENCES documents(id) ON DELETE CASCADE,
                        chunk_index INT NOT NULL,
                        page_number INT,
                        content     TEXT NOT NULL
);

CREATE INDEX idx_chunks_document ON chunks(document_id);