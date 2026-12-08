-- NEXT-TASKS N14 (doc 39), Adel's decisions of 8 Dec 2026.
--
-- 1. Abwab and clips can be deleted, one or many at once. Deleting a bab also deletes the clips that are only in it.
--    A suggestion keeps the name of the bab it was sent for (bab_name) when that bab is deleted (bab_id becomes null),
--    and an accepted suggestion keeps its record when its clip is deleted (clip_id becomes null: the app then says
--    «لم يعد هذا المقطع متاحًا»).
-- 2. A user can edit a suggestion while it waits for review. version counts the user's edits (1 when sent); the admin's
--    decision names the version it was taken on, and a newer one refuses it (409), so the admin sees the changes first.
--    edited_at: the last edit (null: never edited). Editing does not move expires_at.

ALTER TABLE submissions ADD COLUMN bab_name text;
UPDATE submissions s SET bab_name = b.name FROM babs b WHERE b.id = s.bab_id;
ALTER TABLE submissions ALTER COLUMN bab_id DROP NOT NULL;
ALTER TABLE submissions DROP CONSTRAINT submissions_bab_id_fkey;
ALTER TABLE submissions ADD CONSTRAINT submissions_bab_id_fkey
    FOREIGN KEY (bab_id) REFERENCES babs (id) ON DELETE SET NULL;

ALTER TABLE submissions DROP CONSTRAINT submissions_accepted_has_clip_chk;
ALTER TABLE submissions DROP CONSTRAINT submissions_clip_id_fkey;
ALTER TABLE submissions ADD CONSTRAINT submissions_clip_id_fkey
    FOREIGN KEY (clip_id) REFERENCES clips (id) ON DELETE SET NULL;

ALTER TABLE submissions
    ADD COLUMN version   integer NOT NULL DEFAULT 1,
    ADD COLUMN edited_at timestamptz;

CREATE INDEX submissions_created_idx ON submissions (created_at DESC);
