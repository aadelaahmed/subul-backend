package app.subul.infrastructure.linkpicture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import app.subul.application.catalog.LinkPictureFetcher.NoPicture;
import app.subul.application.catalog.LinkPictureFetcher.Picture;
import app.subul.application.catalog.LinkPictureFetcher.Result;
import app.subul.application.catalog.LinkPictureFetcher.Unavailable;

/** yt-dlp prints the post's picture address; the picture is downloaded at once (doc 38). No real yt-dlp runs here. */
class YtDlpLinkPictureFetcherTest {

    static final String TIKTOK = "https://www.tiktok.com/@subul/video/7123456789";
    static final String COVER = "https://p16-common-sign.tiktokcdn.com/obj/cover.jpeg?x-expires=1765382400&x-signature=abc";
    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, 1, 2, 3};

    RestClient.Builder builder;
    MockRestServiceServer server;
    final List<List<String>> commands = new ArrayList<>();

    @BeforeEach
    void setUp() {
        builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
    }

    YtDlpLinkPictureFetcher fetcher(boolean enabled, CommandRunner.Output output) {
        CommandRunner runner = (command, timeout) -> {
            commands.add(command);
            return output;
        };
        return new YtDlpLinkPictureFetcher(new LinkPictureProperties(enabled, "/usr/local/bin/yt-dlp", Duration.ofSeconds(45)),
                runner, builder);
    }

    static CommandRunner.Output printed(String stdout) {
        return new CommandRunner.Output(0, stdout, "");
    }

    @Test
    void runsYtDlpWithoutAShell_theLinkLastAfterDoubleDash_thenDownloadsThePicture() {
        server.expect(requestTo(COVER)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(JPEG, MediaType.IMAGE_JPEG));

        Result result = fetcher(true, printed(COVER + "\n")).fetch(TIKTOK);

        assertThat(result).isInstanceOf(Picture.class);
        assertThat(((Picture) result).bytes()).isEqualTo(JPEG);
        List<String> command = commands.get(0);
        assertThat(command.get(0)).isEqualTo("/usr/local/bin/yt-dlp");
        assertThat(command).contains("--skip-download", "--print", "thumbnail", "--no-playlist", "--no-config");
        assertThat(command.subList(command.size() - 2, command.size())).containsExactly("--", TIKTOK);
        server.verify();
    }

    @Test
    void aLinkThatLooksLikeAnOption_isStillOnlyALink() {
        fetcher(true, printed("")).fetch("--exec=rm -rf /");
        assertThat(commands).as("not an http(s) link: yt-dlp is not even started").isEmpty();
    }

    @Test
    void ytDlpFailing_isNoPicture_withItsLastErrorLine() {
        Result result = fetcher(true, new CommandRunner.Output(1, "",
                "WARNING: something\nERROR: [Instagram] C2abc: Requested content is not available, rate-limit reached or login required"))
                .fetch("https://www.instagram.com/reel/C2abc/");
        assertThat(result).isInstanceOf(NoPicture.class);
        assertThat(((NoPicture) result).why()).contains("login required");
    }

    @Test
    void takingTooLong_isNoPicture() {
        Result result = fetcher(true, new CommandRunner.Output(-1, "", "")).fetch(TIKTOK);
        assertThat(((NoPicture) result).why()).contains("too long");
    }

    @Test
    void noAddressPrinted_isNoPicture() {
        assertThat(fetcher(true, printed("NA\n")).fetch(TIKTOK)).isInstanceOf(NoPicture.class);
    }

    @Test
    void theDownloadFailing_isNoPicture() {
        server.expect(requestTo(COVER)).andRespond(withResourceNotFound());
        assertThat(fetcher(true, printed(COVER)).fetch(TIKTOK)).isInstanceOf(NoPicture.class);
    }

    @Test
    void ytDlpNotInstalled_orTurnedOff_isUnavailable_notTheLinksFault() {
        CommandRunner missing = (command, timeout) -> {
            throw new IOException("Cannot run program \"yt-dlp\": CreateProcess error=2");
        };
        var noTool = new YtDlpLinkPictureFetcher(new LinkPictureProperties(true, "yt-dlp", Duration.ofSeconds(45)),
                missing, builder);
        assertThat(noTool.fetch(TIKTOK)).isInstanceOf(Unavailable.class);

        assertThat(fetcher(false, printed(COVER)).fetch(TIKTOK)).isInstanceOf(Unavailable.class);
        assertThat(commands).isEmpty();
    }
}
