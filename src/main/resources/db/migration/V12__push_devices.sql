-- NEXT-TASKS N19 (Adel, 12 Dec 2026): personal notifications through Firebase. A signed-in phone that keeps «تنبيهات حسابي»
-- on registers its Firebase token here; the person who suggested a clip hears when it is accepted, and admins hear of
-- each new suggestion. A token belongs to one account at a time (the last one signed in on that phone); signing out
-- removes it, and deleting the account removes all of its tokens.
CREATE TABLE push_devices (
    token      text        PRIMARY KEY CHECK (char_length(token) BETWEEN 1 AND 4096),
    user_id    bigint      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    platform   text        NOT NULL CHECK (platform IN ('android', 'ios')),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX push_devices_user_idx ON push_devices (user_id);
