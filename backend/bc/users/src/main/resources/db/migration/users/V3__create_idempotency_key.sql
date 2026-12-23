-- Keys of idempotent operations (ARCHITECTURE-016), copied from the template of the idempotency starter.
CREATE TABLE idempotency_key (
    caller      varchar(512) NOT NULL,
    operation   varchar(100) NOT NULL,
    key         uuid         NOT NULL,
    fingerprint char(64)     NOT NULL,
    result      text,
    created_at  timestamptz  NOT NULL,
    PRIMARY KEY (caller, operation, key)
);

-- Replaced by idempotency_key. New users have no registration id; a later release drops the column.
ALTER TABLE app_user ALTER COLUMN registration_id DROP NOT NULL;
