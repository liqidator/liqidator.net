-- TECHNOLOGY-014: run once per database as an administrator, before the core app starts.
-- Then set each password from your secret store: ALTER ROLE users PASSWORD '...'; and the same for identity.
-- A database that already has `users` needs only the statements for `identity`.
CREATE ROLE users LOGIN;
CREATE SCHEMA users AUTHORIZATION users;
CREATE ROLE identity LOGIN;
CREATE SCHEMA identity AUTHORIZATION identity;
