-- NEXT-TASKS N18 (Adel, 9 Dec 2026): an admin sends one message to every user, "like an important video". It is pushed
-- to the phones through Firebase Cloud Messaging (one topic: the server keeps no device tokens) and shown in the app as
-- an announcement for a week, so people who turned notifications off still see it.
CREATE TABLE broadcasts (
    id         bigserial   PRIMARY KEY,
    title      text        NOT NULL CHECK (btrim(title) <> '' AND char_length(title) <= 80),
    body       text        NOT NULL CHECK (btrim(body) <> '' AND char_length(body) <= 300),
    clip_id    bigint      REFERENCES clips (id) ON DELETE SET NULL,  -- the clip it opens, if any
    sent_by    bigint      REFERENCES users (id) ON DELETE SET NULL,
    sent_at    timestamptz NOT NULL DEFAULT now(),
    pushed     boolean     NOT NULL DEFAULT false,                     -- Firebase accepted it
    push_error text                                                    -- why not, when it did not
);
CREATE INDEX broadcasts_sent_idx ON broadcasts (sent_at DESC);
