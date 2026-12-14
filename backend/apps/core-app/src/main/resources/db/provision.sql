-- TECHNOLOGY-014: run once per database as an administrator, before the core app starts.
-- Then set the password from your secret store: ALTER ROLE users PASSWORD '...';
CREATE ROLE users LOGIN;
CREATE SCHEMA users AUTHORIZATION users;
