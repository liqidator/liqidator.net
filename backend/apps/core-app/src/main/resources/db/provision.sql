-- TECHNOLOGY-014: run once per database as an administrator, before the core app starts.
-- Then set each password from your secret store: ALTER ROLE users PASSWORD '...'; and the same for the others.
-- A database that has some of these roles already needs only the statements for the missing ones.
CREATE ROLE users LOGIN;
CREATE SCHEMA users AUTHORIZATION users;
CREATE ROLE identity LOGIN;
CREATE SCHEMA identity AUTHORIZATION identity;
CREATE ROLE outbox LOGIN;
CREATE SCHEMA outbox AUTHORIZATION outbox;
