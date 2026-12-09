package app.subul.infrastructure.linkpreview;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import app.subul.domain.catalog.VideoMetadata;
import app.subul.infrastructure.linkpicture.YtDlpLinkPreviewClient;
import app.subul.infrastructure.oembed.OEmbedClient;

/** oEmbed first, yt-dlp only when oEmbed gave nothing (doc 41). */
class LinkPreviewsTest {

    final OEmbedClient oembed = mock(OEmbedClient.class);
    final YtDlpLinkPreviewClient ytDlp = mock(YtDlpLinkPreviewClient.class);
    final LinkPreviews previews = new LinkPreviews(oembed, ytDlp);

    @Test
    void theOEmbedAnswerWins_andYtDlpIsNotRun() {
        var song = new VideoMetadata("Track", "Artist", null, "https://i1.sndcdn.com/a.jpg");
        when(oembed.fetch("https://soundcloud.com/a/b")).thenReturn(Optional.of(song));

        assertThat(previews.fetch("https://soundcloud.com/a/b")).contains(song);
        verify(ytDlp, never()).fetch("https://soundcloud.com/a/b");
    }

    @Test
    void withoutAnOEmbedAnswer_ytDlpIsAsked() {
        var post = new VideoMetadata("الصبر", "subul", 60, null);
        when(oembed.fetch("https://www.tiktok.com/@a/video/1")).thenReturn(Optional.empty());
        when(ytDlp.fetch("https://www.tiktok.com/@a/video/1")).thenReturn(Optional.of(post));

        assertThat(previews.fetch("https://www.tiktok.com/@a/video/1")).contains(post);
    }
}
