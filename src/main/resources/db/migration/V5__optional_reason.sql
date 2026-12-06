-- Why a clip fits its bab is now optional on a suggestion: people who just want to share a link can.
-- A blank reason is stored as NULL (the existing CHECK still refuses an empty string).
ALTER TABLE submissions ALTER COLUMN reason DROP NOT NULL;
