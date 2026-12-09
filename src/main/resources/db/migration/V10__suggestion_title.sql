-- NEXT-TASKS N17 (Adel, 9 Dec 2026): a user may give the clip a title when suggesting it (optional). The admin's review
-- page starts with it (else the link's own title) and the admin still needs a title to accept.
ALTER TABLE submissions ADD COLUMN title text CHECK (title IS NULL OR (btrim(title) <> '' AND char_length(title) <= 200));
