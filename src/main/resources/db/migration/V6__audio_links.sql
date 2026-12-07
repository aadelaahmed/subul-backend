-- A clip can now have a video link (to watch), an audio link (to listen to: SoundCloud, Spotify, YouTube Music...),
-- or both; at least one. Both point at rows of videos, which from now on holds every outside link, watched or
-- heard. One start and end time serves both links: they are the same recording. Which sites are audio is a
-- server setting (app.videos.audio-hosts), not this file.

ALTER TABLE clips ALTER COLUMN video_id DROP NOT NULL;
ALTER TABLE clips ADD COLUMN audio_id bigint REFERENCES videos (id) ON DELETE RESTRICT;
CREATE INDEX clips_audio_id_idx ON clips (audio_id);

-- Until now a SoundCloud or Spotify link was a clip's only link: it becomes the clip's audio link.
UPDATE clips c SET audio_id = c.video_id, video_id = NULL
FROM videos v
WHERE v.id = c.video_id
  AND v.url ~* '^https://([a-z0-9-]+\.)*(soundcloud\.com|spotify\.com|spotify\.link)(/|$)';

ALTER TABLE clips ADD CONSTRAINT clips_has_link_chk CHECK (video_id IS NOT NULL OR audio_id IS NOT NULL);

-- Suggestions: the same two links, each with its key (platform:externalId) for grouping and duplicates.
ALTER TABLE submissions ALTER COLUMN url DROP NOT NULL;
ALTER TABLE submissions ALTER COLUMN video_key DROP NOT NULL;
ALTER TABLE submissions ADD COLUMN audio_url text;
ALTER TABLE submissions ADD COLUMN audio_key text;
CREATE INDEX submissions_audio_key_idx ON submissions (audio_key);

UPDATE submissions SET audio_url = url, audio_key = video_key, url = NULL, video_key = NULL
WHERE url ~* '^(https?://)?([a-z0-9-]+\.)*(soundcloud\.com|spotify\.com|spotify\.link)(/|$|\?|#)';

ALTER TABLE submissions ADD CONSTRAINT submissions_has_link_chk CHECK (
    (url IS NOT NULL AND video_key IS NOT NULL) OR (audio_url IS NOT NULL AND audio_key IS NOT NULL));
