package app.subul.domain.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** NEXT-TASKS N17: which links are a whole playlist. */
class PlaylistsTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "https://www.youtube.com/playlist?list=PLOBi4uttOqkM",
            "https://youtube.com/playlist?list=PL123&si=abc",
            "youtube.com/playlist?si=x&list=PL123",
            "https://m.youtube.com/playlist?list=PL123",
            "https://music.youtube.com/playlist?list=OLAK5uy_abc",
            "https://soundcloud.com/some-artist/sets/a-series",
            "https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M",
            "https://open.spotify.com/intl-ar/album/4aawyAB9vmqN3uQ7FjRGTy",
            "https://open.spotify.com/show/2MAi0BvDc6GTFvKFPXnkCL",
    })
    void playlists(String url) {
        assertThat(Playlists.isPlaylist(url)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PL123",  // one video inside a playlist: that video
            "https://youtu.be/dQw4w9WgXcQ?list=PL123",
            "https://www.youtube.com/playlist",                       // no list
            "https://soundcloud.com/some-artist/an-episode",
            "https://soundcloud.com/some-artist/sets",
            "https://open.spotify.com/episode/4rOoJ6Egrf8K2IrywzwOMk",
            "https://www.facebook.com/watch/?v=1",
    })
    void notPlaylists(String url) {
        assertThat(Playlists.isPlaylist(url)).isFalse();
    }

    @org.junit.jupiter.api.Test
    void theMainLinkDecides() {
        assertThat(Playlists.mainIsPlaylist(null, "https://soundcloud.com/a/sets/b")).isTrue();
        assertThat(Playlists.mainIsPlaylist("https://youtu.be/dQw4w9WgXcQ", "https://soundcloud.com/a/sets/b")).isFalse();
        assertThat(Playlists.mainIsPlaylist("  ", null)).isFalse();
    }

    @org.junit.jupiter.api.Test
    void aPlaylistIsLong() {
        ClipLengths lengths = new ClipLengths(new LengthBands(8, 45));
        assertThat(lengths.compute(null, 0, null, "https://www.youtube.com/playlist?list=PL1")).isEqualTo(ClipLength.LONG);
    }
}
