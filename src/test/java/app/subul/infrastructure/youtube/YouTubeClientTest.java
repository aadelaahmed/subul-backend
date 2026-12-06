package app.subul.infrastructure.youtube;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import app.subul.domain.catalog.VideoMetadata;

class YouTubeClientTest {

    static final String ID = "dQw4w9WgXcQ";
    static final String VIDEO_JSON = """
            {"kind":"youtube#videoListResponse","items":[{"id":"dQw4w9WgXcQ",
              "snippet":{"title":"حلقة ١","channelTitle":"بودكاست وعي","description":"…",
                "thumbnails":{"default":{"url":"d.jpg","width":120},"high":{"url":"h.jpg","width":480}}},
              "contentDetails":{"duration":"PT1H30M","dimension":"2d"}}]}
            """;

    RestClient.Builder builder;
    MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
    }

    YouTubeClient client(String key) {
        return new YouTubeClient(new YouTubeProperties(key), builder);
    }

    @Test
    void readsTitleChannelDurationAndBestThumbnail() {
        YouTubeClient yt = client("KEY");
        server.expect(requestTo(startsWith(YouTubeClient.BASE_URL + "/videos")))
                .andExpect(method(HttpMethod.GET))
                .andExpect(queryParam("id", ID))
                .andExpect(queryParam("key", "KEY"))
                .andRespond(withSuccess(VIDEO_JSON, MediaType.APPLICATION_JSON));

        assertThat(yt.fetch(ID)).contains(new VideoMetadata("حلقة ١", "بودكاست وعي", 5400, "h.jpg"));
        server.verify();
    }

    @Test
    void unknownVideoGivesNothing() {
        YouTubeClient yt = client("KEY");
        server.expect(requestTo(startsWith(YouTubeClient.BASE_URL)))
                .andRespond(withSuccess("{\"items\":[]}", MediaType.APPLICATION_JSON));
        assertThat(yt.fetch(ID)).isEmpty();
    }

    @Test
    void youTubeErrorNeverBreaksTheCaller() {
        YouTubeClient yt = client("KEY");
        server.expect(requestTo(startsWith(YouTubeClient.BASE_URL))).andRespond(withServerError());
        assertThat(yt.fetch(ID)).isEmpty();
    }

    @Test
    void withoutApiKeyNoRequestIsMade() {
        YouTubeClient yt = client("");
        assertThat(yt.fetch(ID)).isEmpty();
        server.verify();  // no expectations set, so any request would have failed
    }
}
