-- Pictures kept on this server (NEXT-TASKS N12, doc 38). TikTok, Instagram and Facebook stopped giving a picture in
-- their link previews (2025-2026), and the picture links their pages carry expire within days. So the server keeps
-- its own small JPEG (re-encoded, at most 800 px a side, without the photo's metadata), in two ways:
--
-- 1. video_pictures: fetched automatically, once per link, with yt-dlp when a clip has a TikTok, Instagram or Facebook
--    link (LinkPictureService). videos.picture_at says when (null: none yet); picture_tries / picture_tried_at count
--    the failed attempts, so a link that never works is not asked forever. It stands in for the site's picture, so the
--    admin's «استخدم صورة الفيديو» switch covers it too.
-- 2. clip_pictures: chosen by an admin for one clip (ClipPictureService): when the automatic one failed or does not
--    suit the clip. Users see it before anything else.

CREATE TABLE video_pictures (
    video_id   bigint PRIMARY KEY REFERENCES videos (id) ON DELETE CASCADE,
    image      bytea       NOT NULL,
    width      integer     NOT NULL,
    height     integer     NOT NULL,
    updated_at timestamptz NOT NULL
);

ALTER TABLE videos
    ADD COLUMN picture_at       timestamptz,
    ADD COLUMN picture_tries    smallint NOT NULL DEFAULT 0,
    ADD COLUMN picture_tried_at timestamptz;

CREATE TABLE clip_pictures (
    clip_id    bigint PRIMARY KEY REFERENCES clips (id) ON DELETE CASCADE,
    image      bytea       NOT NULL,
    width      integer     NOT NULL,
    height     integer     NOT NULL,
    updated_at timestamptz NOT NULL
);
