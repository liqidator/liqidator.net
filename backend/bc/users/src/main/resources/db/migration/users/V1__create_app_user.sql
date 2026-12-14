-- Email is deliberately not unique (BUSINESS/USERS-002).
CREATE TABLE app_user (
    id              uuid         PRIMARY KEY,
    registration_id uuid         NOT NULL UNIQUE,
    email           varchar(254) NOT NULL,
    first_name      varchar(100),
    last_name       varchar(100)
);
