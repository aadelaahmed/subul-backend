package app.subul.domain.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Links and thumbnails the app is sent for each clip. */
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
}
