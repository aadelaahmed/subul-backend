-- How long a clip is to watch: short, medium or long. The person suggesting chooses it; the admin
-- chooses it for clips they add and can change it. From now on the code never guesses it.
--
-- Rows from before this migration are labelled once here, with the app.clip-lengths minutes (Flyway
-- placeholders, see application.yml; 8 and 45 by default): a Short, TikTok or Reel link, or a known
-- length under ${shortUnderMinutes} minutes, is short; up to ${longOverMinutes} minutes is medium;
-- longer, or unknown, is long. Admins can correct any of them afterwards.

ALTER TABLE clips ADD COLUMN length text NOT NULL DEFAULT 'long' CHECK (length IN ('short', 'medium', 'long'));

UPDATE clips c SET length = CASE
        WHEN v.url ~* '(^|//|\.)(youtube\.com/shorts/|tiktok\.com/|instagram\.com/([^/?#]+/)?reels?/|instagr\.am/([^/?#]+/)?reels?/|facebook\.com/reel/)'
          -- videos.url is the clean link (a Short becomes watch?v=), so also look at what the user sent.
          OR EXISTS (SELECT 1 FROM submissions s
                     WHERE s.clip_id = c.id
                       AND s.url ~* '(^|//|\.)(youtube\.com/shorts/|tiktok\.com/|instagram\.com/([^/?#]+/)?reels?/|instagr\.am/([^/?#]+/)?reels?/|facebook\.com/reel/)')
          OR COALESCE(c.end_sec, v.duration_sec) - c.start_sec < ${shortUnderMinutes} * 60 THEN 'short'
        WHEN COALESCE(c.end_sec, v.duration_sec) - c.start_sec <= ${longOverMinutes} * 60 THEN 'medium'
        ELSE 'long' END
FROM videos v
WHERE v.id = c.video_id;

-- From now on the code always sets it; no silent default.
ALTER TABLE clips ALTER COLUMN length DROP DEFAULT;

ALTER TABLE submissions ADD COLUMN length text CHECK (length IN ('short', 'medium', 'long'));

UPDATE submissions SET length = CASE
    WHEN url ~* '(^|//|\.)(youtube\.com/shorts/|tiktok\.com/|instagram\.com/([^/?#]+/)?reels?/|instagr\.am/([^/?#]+/)?reels?/|facebook\.com/reel/)'
      OR end_sec - COALESCE(start_sec, 0) < ${shortUnderMinutes} * 60 THEN 'short'
    WHEN end_sec - COALESCE(start_sec, 0) <= ${longOverMinutes} * 60 THEN 'medium'
    ELSE 'long' END;

ALTER TABLE submissions ALTER COLUMN length SET NOT NULL;
