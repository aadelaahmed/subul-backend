package app.subul.infrastructure.oembed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.hamcrest.Matchers.startsWith;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import app.subul.domain.catalog.VideoMetadata;

/** The SoundCloud and Spotify previews: what is asked, what is kept, and that a failure only means no picture. */
class OEmbedClientTest {

    static final String TRACK = "https://soundcloud.com/waey-podcast/episode-12";

    RestClient.Builder builder;
    MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
    }

    OEmbedClient client(boolean enabled) {
        return new OEmbedClient(new OEmbedProperties(enabled), builder);
    }

    @Test
    void soundCloudGivesTheTitleAuthorAndArtwork() {
        server.expect(requestTo(startsWith(OEmbedClient.SOUNDCLOUD)))
                .andExpect(method(HttpMethod.GET))
                .andExpect(queryParam("url", "https%3A%2F%2Fsoundcloud.com%2Fwaey-podcast%2Fepisode-12"))
                .andRespond(withSuccess("""
                        {"version":1,"type":"rich","provider_name":"SoundCloud","title":"حلقة ١٢ by بودكاست وعي",
                         "author_name":"بودكاست وعي","thumbnail_url":"https://i1.sndcdn.com/artworks-x-t500x500.jpg",
                         "html":"<iframe></iframe>"}
                        """, MediaType.APPLICATION_JSON));

        VideoMetadata meta = client(true).fetch(TRACK).orElseThrow();

        assertThat(meta.thumbnailUrl()).isEqualTo("https://i1.sndcdn.com/artworks-x-t500x500.jpg");
        assertThat(meta.title()).isEqualTo("حلقة ١٢ by بودكاست وعي");
        assertThat(meta.channelTitle()).isEqualTo("بودكاست وعي");
        assertThat(meta.durationSec()).isNull();  // oEmbed gives no length
        server.verify();
    }

    @Test
    void spotifyToo() {
        server.expect(requestTo(startsWith(OEmbedClient.SPOTIFY)))
                .andRespond(withSuccess("""
                        {"title":"Episode 3","thumbnail_url":"https://i.scdn.co/image/abc","type":"rich"}
                        """, MediaType.APPLICATION_JSON));

        VideoMetadata meta = client(true).fetch("https://open.spotify.com/episode/4rOoJ6Egrf8K2IrywzwOMk").orElseThrow();

        assertThat(meta.thumbnailUrl()).isEqualTo("https://i.scdn.co/image/abc");
        assertThat(meta.channelTitle()).isNull();
    }

    @Test
    void otherSitesAreNotAsked_andTurningItOffAsksNobody() {
        assertThat(client(true).fetch("https://facebook.com/watch?v=1")).isEmpty();
        assertThat(client(true).fetch("https://notsoundcloud.com/a")).isEmpty();
        assertThat(client(true).fetch("not a link")).isEmpty();
        assertThat(client(false).fetch(TRACK)).isEmpty();
        server.verify();  // no request at all
    }

    @Test
    void anUnknownTrackOrAFailureIsJustNoPicture() {
        server.expect(requestTo(startsWith(OEmbedClient.SOUNDCLOUD))).andRespond(withResourceNotFound());
        assertThat(client(true).fetch(TRACK)).isEmpty();
    }

    @Test
    void theSitesAsked() {
        assertThat(OEmbedClient.endpointFor("https://on.soundcloud.com/AbC")).isEqualTo(OEmbedClient.SOUNDCLOUD);
        assertThat(OEmbedClient.endpointFor("https://spotify.link/x")).isEqualTo(OEmbedClient.SPOTIFY);
        // YouTube: only asked when its API gave nothing (VideoService decides; doc 41).
        assertThat(OEmbedClient.endpointFor("https://www.youtube.com/watch?v=x")).isEqualTo(OEmbedClient.YOUTUBE);
        assertThat(OEmbedClient.endpointFor("https://youtu.be/x")).isEqualTo(OEmbedClient.YOUTUBE);
        assertThat(OEmbedClient.endpointFor("https://www.tiktok.com/@a/video/1")).isNull();
        assertThat(OEmbedClient.endpointFor("https://notyoutube.com/x")).isNull();
    }
}
