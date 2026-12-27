-- Template (ARCHITECTURE-015): each BC with idempotent operations copies this into a migration of its own schema.
CREATE TABLE idempotency_key (
    caller      varchar(512) NOT NULL,
    operation   varchar(100) NOT NULL,
    key         uuid         NOT NULL,
    fingerprint char(64)     NOT NULL,
    result      text,
    created_at  timestamptz  NOT NULL,
    PRIMARY KEY (caller, operation, key)
);
