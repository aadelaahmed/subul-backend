-- Short, medium or long is now computed, not chosen: from the clip's span (end time, or the video's
-- length, minus the start), with the app.clip-lengths minutes (Flyway placeholders, see application.yml;
-- 8 and 45 by default). A Short, TikTok or Reel link is always short. When the span can't be known
-- (no end time and a site that gives no length) the admin picks it while reviewing.
--
-- length_manual: the admin picked this clip's length by hand, so a change of times keeps it.

ALTER TABLE clips ADD COLUMN length_manual boolean NOT NULL DEFAULT false;

-- Clips added since V3 had their length chosen by a person: compute it wherever the span is known.
UPDATE clips c SET length = CASE
        WHEN v.url ~* '(^|//|\.)(youtube\.com/shorts/|tiktok\.com/|instagram\.com/([^/?#]+/)?reels?/|instagr\.am/([^/?#]+/)?reels?/|facebook\.com/reel/)'
          OR COALESCE(c.end_sec, v.duration_sec) - c.start_sec < ${shortUnderMinutes} * 60 THEN 'short'
        WHEN COALESCE(c.end_sec, v.duration_sec) - c.start_sec <= ${longOverMinutes} * 60 THEN 'medium'
        ELSE 'long' END
FROM videos v
WHERE v.id = c.video_id
  AND (COALESCE(c.end_sec, v.duration_sec) IS NOT NULL
       OR v.url ~* '(^|//|\.)(youtube\.com/shorts/|tiktok\.com/|instagram\.com/([^/?#]+/)?reels?/|instagr\.am/([^/?#]+/)?reels?/|facebook\.com/reel/)');

-- A suggestion's length is what the server could compute when it arrived; null: the admin picks it.
ALTER TABLE submissions ALTER COLUMN length DROP NOT NULL;
