-- BUSINESS/IDENTITY-005: kept until the user is created. Registrations that are already pending have none.
ALTER TABLE pending_registration ADD COLUMN date_of_birth date;
