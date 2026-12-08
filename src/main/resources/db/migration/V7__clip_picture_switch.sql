-- «استخدم صورة الفيديو»: whether a clip shows its link's picture (YouTube's, else the audio link's artwork). On by
-- default, as every clip did until now; an admin turns it off for a clip whose picture does not suit it, and the app
-- then shows Subul's own picture. The link's picture stays in videos.thumbnail_url, so it can be turned back on.

ALTER TABLE clips ADD COLUMN use_video_picture boolean NOT NULL DEFAULT true;
