-- Short or long: people choose quick clips or full lessons. The choice is made when suggesting and
-- the admin can change it. Rows from before this migration get the same guess as ClipLength.guess():
-- a Short, TikTok or Reel link, or a known length of 180 seconds or less, is short; the rest is long.
-- The pattern below is ClipLength.SHORT_FORM_LINK; keep the two the same.

ALTER TABLE clips ADD COLUMN length text NOT NULL DEFAULT 'long' CHECK (length IN ('short', 'long'));

UPDATE clips c SET length = 'short'
FROM videos v
WHERE v.id = c.video_id
  AND (v.url ~* '(^|//|\.)(youtube\.com/shorts/|tiktok\.com/|instagram\.com/([^/?#]+/)?reels?/|instagr\.am/([^/?#]+/)?reels?/|facebook\.com/reel/)'
       -- videos.url is the clean link (a Short becomes watch?v=), so also look at what the user sent.
       OR EXISTS (SELECT 1 FROM submissions s
                  WHERE s.clip_id = c.id
                    AND s.url ~* '(^|//|\.)(youtube\.com/shorts/|tiktok\.com/|instagram\.com/([^/?#]+/)?reels?/|instagr\.am/([^/?#]+/)?reels?/|facebook\.com/reel/)')
       OR COALESCE(c.end_sec, v.duration_sec) - c.start_sec <= 180);

-- From now on the code always decides; no silent default.
ALTER TABLE clips ALTER COLUMN length DROP DEFAULT;

ALTER TABLE submissions ADD COLUMN length text CHECK (length IN ('short', 'long'));

UPDATE submissions SET length = CASE
    WHEN url ~* '(^|//|\.)(youtube\.com/shorts/|tiktok\.com/|instagram\.com/([^/?#]+/)?reels?/|instagr\.am/([^/?#]+/)?reels?/|facebook\.com/reel/)'
      OR end_sec - COALESCE(start_sec, 0) <= 180 THEN 'short'
    ELSE 'long' END;

ALTER TABLE submissions ALTER COLUMN length SET NOT NULL;
