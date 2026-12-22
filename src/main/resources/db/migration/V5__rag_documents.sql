CREATE TABLE rag_document (
                              id            VARCHAR(36)  PRIMARY KEY,
                              tenant_id     VARCHAR(36)  NOT NULL,
                              owner_email   VARCHAR(255) NOT NULL,
                              filename      VARCHAR(255) NOT NULL,
                              content_hash  VARCHAR(64)  NOT NULL,
                              status        VARCHAR(20)  NOT NULL,
                              chunk_count   INTEGER      NOT NULL DEFAULT 0,
                              created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
                              CONSTRAINT uk_rag_document_owner_hash UNIQUE (tenant_id, owner_email, content_hash)
);
CREATE INDEX idx_rag_document_owner ON rag_document (tenant_id, owner_email);