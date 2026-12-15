-- Soft delete (BUSINESS/USERS-004): the row stays, deleted_at records when the user was deleted.
ALTER TABLE app_user ADD COLUMN deleted_at timestamptz;
