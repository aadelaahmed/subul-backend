-- Subul schema v1. See "Subul — Database Design and Rationale" for the reasoning behind each choice.

-- Topics on the home screen, e.g. "التوبة".
CREATE TABLE babs (
    id           bigserial   PRIMARY KEY,
    slug         text        NOT NULL UNIQUE CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    name         text        NOT NULL CHECK (btrim(name) <> ''),
    description  text,
    sort_order   integer     NOT NULL DEFAULT 0,
    is_published boolean     NOT NULL DEFAULT false,
    created_at   timestamptz NOT NULL DEFAULT now(),
    updated_at   timestamptz NOT NULL DEFAULT now()
);

-- A show or channel, e.g. "بودكاست وعي". Optional on videos.
CREATE TABLE sources (
    id          bigserial   PRIMARY KEY,
    name        text        NOT NULL CHECK (btrim(name) <> ''),
    url         text,
    image_url   text,
    description text,
    created_at  timestamptz NOT NULL DEFAULT now()
);

-- People who signed in. No passwords: identity comes from Google or Apple.
CREATE TABLE users (
    id            bigserial   PRIMARY KEY,
    provider      text        NOT NULL CHECK (provider IN ('google', 'apple', 'dev')),
    provider_sub  text        NOT NULL,
    display_name  text,
    email         text,
    role          text        NOT NULL DEFAULT 'user' CHECK (role IN ('user', 'admin')),
    created_at    timestamptz NOT NULL DEFAULT now(),
    last_login_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (provider, provider_sub)
);

-- One row per external video. Metadata only; we never host media.
CREATE TABLE videos (
    id            bigserial   PRIMARY KEY,
    platform      text        NOT NULL CHECK (platform IN ('youtube', 'other')),
    external_id   text        NOT NULL,
    url           text        NOT NULL,
    title         text,
    channel_title text,
    duration_sec  integer     CHECK (duration_sec > 0),
    thumbnail_url text,
    source_id     bigint      REFERENCES sources (id) ON DELETE SET NULL,
    fetched_at    timestamptz,
    created_at    timestamptz NOT NULL DEFAULT now(),
    UNIQUE (platform, external_id)
);
CREATE INDEX videos_source_id_idx ON videos (source_id);

-- The core unit: a segment of a video about one topic.
CREATE TABLE clips (
    id           bigserial   PRIMARY KEY,
    video_id     bigint      NOT NULL REFERENCES videos (id) ON DELETE RESTRICT,
    start_sec    integer     NOT NULL DEFAULT 0,
    end_sec      integer,
    title        text        NOT NULL CHECK (btrim(title) <> ''),
    summary      text,
    is_published boolean     NOT NULL DEFAULT true,
    created_by   bigint      REFERENCES users (id) ON DELETE SET NULL,
    created_at   timestamptz NOT NULL DEFAULT now(),
    updated_at   timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT clips_times_chk CHECK (start_sec >= 0 AND (end_sec IS NULL OR end_sec > start_sec))
);
CREATE INDEX clips_video_id_idx ON clips (video_id);

-- Which clip appears in which bab, and in what order inside that bab.
CREATE TABLE clip_babs (
    clip_id    bigint  NOT NULL REFERENCES clips (id) ON DELETE CASCADE,
    bab_id     bigint  NOT NULL REFERENCES babs (id) ON DELETE CASCADE,
    sort_order integer NOT NULL DEFAULT 0,
    PRIMARY KEY (clip_id, bab_id)
);
CREATE INDEX clip_babs_bab_order_idx ON clip_babs (bab_id, sort_order, clip_id);

-- User suggestions. Kept apart from published content until an admin accepts them.
CREATE TABLE submissions (
    id          bigserial   PRIMARY KEY,
    user_id     bigint      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    url         text        NOT NULL,
    video_key   text        NOT NULL,  -- normalized "youtube:<id>"; groups duplicates; NOT unique on purpose
    bab_id      bigint      NOT NULL REFERENCES babs (id) ON DELETE RESTRICT,
    start_sec   integer,
    end_sec     integer,
    reason      text        NOT NULL CHECK (btrim(reason) <> ''),
    status      text        NOT NULL DEFAULT 'pending'
                            CHECK (status IN ('pending', 'accepted', 'rejected', 'expired')),
    expires_at  timestamptz NOT NULL,
    reviewed_by bigint      REFERENCES users (id) ON DELETE SET NULL,
    reviewed_at timestamptz,
    review_note text,
    clip_id     bigint      REFERENCES clips (id),  -- no cascade: an accepted suggestion must keep its clip
    created_at  timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT submissions_times_chk CHECK (
        (start_sec IS NULL OR start_sec >= 0) AND
        (end_sec IS NULL OR start_sec IS NULL OR end_sec > start_sec)),
    CONSTRAINT submissions_accepted_has_clip_chk CHECK (status <> 'accepted' OR clip_id IS NOT NULL)
);
CREATE INDEX submissions_pending_expiry_idx ON submissions (expires_at) WHERE status = 'pending';
CREATE INDEX submissions_video_key_idx ON submissions (video_key);
CREATE INDEX submissions_user_created_idx ON submissions (user_id, created_at DESC);
