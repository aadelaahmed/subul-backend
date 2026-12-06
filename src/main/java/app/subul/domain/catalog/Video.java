package app.subul.domain.catalog;

import java.time.OffsetDateTime;

/**
 * A video on another site that clips point into. We store the link and what the site told us about it,
 * never the content. {@code fetchedAt} is when metadata last arrived (null: never), so a video is looked
 * up on YouTube at most once.
 */
public record Video(long id, String platform, String externalId, String url, String title,
                    String channelTitle, Integer durationSec, String thumbnailUrl, Long sourceId,
                    OffsetDateTime fetchedAt) {
}
