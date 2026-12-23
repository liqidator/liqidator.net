-- BUSINESS/IDENTITY-005: the code that verifies an entered email. All code columns are empty once the email is verified,
-- which is also right for the rows that exist already.
ALTER TABLE pending_registration
    ADD COLUMN code_hash           varchar(64),
    ADD COLUMN code_valid_until    timestamptz,
    ADD COLUMN code_attempts       integer NOT NULL DEFAULT 0,
    ADD COLUMN codes_sent          integer NOT NULL DEFAULT 0,
    ADD COLUMN codes_counted_since timestamptz,
    ADD COLUMN code_sent_at        timestamptz,
    ADD COLUMN version             bigint  NOT NULL DEFAULT 0,
    ADD CONSTRAINT pending_registration_code_complete
        CHECK (num_nulls(code_hash, code_valid_until, codes_counted_since, code_sent_at) IN (0, 4));
