-- BUSINESS/IDENTITY-006: the account as the identity provider names it. Several accounts may belong to one user
-- (IDENTITY-002), so user_id is not unique. No foreign key: users is another BC's schema.
CREATE TABLE external_account (
    issuer    varchar(255) NOT NULL,
    subject   varchar(255) NOT NULL,
    user_id   uuid         NOT NULL,
    linked_at timestamptz  NOT NULL,
    PRIMARY KEY (issuer, subject)
);

-- BUSINESS/IDENTITY-005: saved before the user is created, removed when the account is linked.
CREATE TABLE pending_registration (
    id              uuid         PRIMARY KEY,
    issuer          varchar(255) NOT NULL,
    subject         varchar(255) NOT NULL,
    idempotency_key uuid         NOT NULL,
    email           varchar(254) NOT NULL,
    first_name      varchar(100),
    last_name       varchar(100),
    created_at      timestamptz  NOT NULL,
    UNIQUE (issuer, subject)
);
