package app.subul.video;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import app.subul.common.ApiException;
import app.subul.common.Cursor;
import app.subul.common.Page;

class SmallHelpersTest {

    @Test
    void openUrlAddsStartTimeForYouTubeOnly() {
        assertThat(OpenUrls.forClip("youtube", "dQw4w9WgXcQ", null, 2040))
                .isEqualTo("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=2040s");
        assertThat(OpenUrls.forClip("youtube", "dQw4w9WgXcQ", null, 0))
                .isEqualTo("https://www.youtube.com/watch?v=dQw4w9WgXcQ");
        assertThat(OpenUrls.forClip("other", "x", "https://a.com/b", 30)).isEqualTo("https://a.com/b");
    }

    @Test
    void vimeoAndMediaFilesOpenAtTheStartOtherSitesSayTheyCannot() {
        assertThat(OpenUrls.forClip("other", "x", "https://vimeo.com/123456", 90)).isEqualTo("https://vimeo.com/123456#t=90s");
        assertThat(OpenUrls.forClip("other", "x", "https://cdn.example.com/a/Lesson.MP4", 90))
                .isEqualTo("https://cdn.example.com/a/Lesson.MP4#t=90");
        assertThat(OpenUrls.forClip("other", "x", "https://tiktok.com/@u/video/7", 90)).isEqualTo("https://tiktok.com/@u/video/7");
        assertThat(OpenUrls.forClip("other", "x", "https://vimeo.com/123456", 0)).isEqualTo("https://vimeo.com/123456");

        assertThat(OpenUrls.opensAtStart("youtube", null, 90)).isTrue();
        assertThat(OpenUrls.opensAtStart("other", "https://vimeo.com/123456", 90)).isTrue();
        assertThat(OpenUrls.opensAtStart("other", "https://cdn.example.com/a/lesson.mp3", 90)).isTrue();
        assertThat(OpenUrls.opensAtStart("other", "https://tiktok.com/@u/video/7", 90)).isFalse();
        assertThat(OpenUrls.opensAtStart("other", "https://tiktok.com/@u/video/7", 0)).isTrue();

        // SoundCloud takes the start as #t=m:ss; Spotify episode links cannot carry one.
        assertThat(OpenUrls.forClip("other", "x", "https://soundcloud.com/show/ep", 90))
                .isEqualTo("https://soundcloud.com/show/ep#t=1:30");
        assertThat(OpenUrls.forClip("other", "x", "https://soundcloud.com/show/ep", 3725))
                .isEqualTo("https://soundcloud.com/show/ep#t=1:02:05");
        assertThat(OpenUrls.opensAtStart("other", "https://soundcloud.com/show/ep", 90)).isTrue();
        assertThat(OpenUrls.opensAtStart("other", "https://open.spotify.com/episode/X", 90)).isFalse();
    }

    @Test
    void youTubeVideosAlwaysHaveAThumbnail() {
        assertThat(Thumbnails.forVideo("youtube", "dQw4w9WgXcQ", null))
                .isEqualTo("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg");
        assertThat(Thumbnails.forVideo("youtube", "dQw4w9WgXcQ", " ")).endsWith("/hqdefault.jpg");
        assertThat(Thumbnails.forVideo("youtube", "dQw4w9WgXcQ", "https://i.ytimg.com/vi/x/maxresdefault.jpg"))
                .isEqualTo("https://i.ytimg.com/vi/x/maxresdefault.jpg");
        assertThat(Thumbnails.forVideo("other", "https://vimeo.com/1", null)).isNull();
    }

    @Test
    void youTubeDurations() {
        assertThat(YouTubeDurations.toSeconds("PT1H30M")).isEqualTo(5400);
        assertThat(YouTubeDurations.toSeconds("PT4M13S")).isEqualTo(253);
        assertThat(YouTubeDurations.toSeconds("P1DT2H")).isEqualTo(93600);
        assertThat(YouTubeDurations.toSeconds("P0D")).isNull();  // live streams
        assertThat(YouTubeDurations.toSeconds("garbage")).isNull();
    }

    @Test
    void cursorRoundTrips() {
        Cursor c = new Cursor(7, 42);
        assertThat(Cursor.decode(c.encode())).isEqualTo(c);
        assertThat(Cursor.decode(null)).isSameAs(Cursor.START);
        assertThatThrownBy(() -> Cursor.decode("not-a-cursor!!")).isInstanceOf(ApiException.class);
    }

    @Test
    void pageDropsTheExtraRowAndPointsAtTheLastItem() {
        Page<Integer> page = Page.of(List.of(1, 2, 3), 2, i -> new Cursor(i, i));
        assertThat(page.items()).containsExactly(1, 2);
        assertThat(Cursor.decode(page.nextCursor())).isEqualTo(new Cursor(2, 2));

        Page<Integer> last = Page.of(List.of(1, 2), 2, i -> new Cursor(i, i));
        assertThat(last.nextCursor()).isNull();
        assertThat(Page.clampLimit(null)).isEqualTo(20);
        assertThat(Page.clampLimit(500)).isEqualTo(100);
        assertThat(Page.clampLimit(0)).isEqualTo(1);
    }
}
