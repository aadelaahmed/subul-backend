package app.subul.infrastructure.linkpicture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import app.subul.domain.catalog.VideoMetadata;

/** yt-dlp prints a TikTok, Instagram or Facebook post's title, author and length (doc 41). No real yt-dlp runs here. */
class YtDlpLinkPreviewClientTest {

    static final String TIKTOK = "https://www.tiktok.com/@subul/video/7123456789";

    final List<List<String>> commands = new ArrayList<>();
    final List<Duration> waits = new ArrayList<>();

    YtDlpLinkPreviewClient client(boolean enabled, CommandRunner.Output output) {
        CommandRunner runner = (command, timeout) -> {
            commands.add(command);
            waits.add(timeout);
            return output;
        };
        return new YtDlpLinkPreviewClient(new LinkPictureProperties(enabled, "/usr/local/bin/yt-dlp", Duration.ofSeconds(45)),
                runner);
    }

    static CommandRunner.Output printed(String stdout) {
        return new CommandRunner.Output(0, stdout, "");
    }

    @Test
    void readsTheTitleAuthorAndLength_withoutAShell_theLinkLast_waitingAtMost20Seconds() {
        var meta = client(true, printed("الصبر عند الصدمة الأولى\nsubul\n312.4\n")).fetch(TIKTOK);

        assertThat(meta).contains(new VideoMetadata("الصبر عند الصدمة الأولى", "subul", 312, null));
        List<String> command = commands.get(0);
        assertThat(command.get(0)).isEqualTo("/usr/local/bin/yt-dlp");
        assertThat(command).contains("--skip-download", "--no-config", "%(title)s", "%(uploader)s", "%(duration)s");
        assertThat(command.subList(command.size() - 2, command.size())).containsExactly("--", TIKTOK);
        assertThat(waits).containsExactly(YtDlpLinkPreviewClient.MAX_WAIT);
    }

    @Test
    void naFieldsAreLeftOut_aLongCaptionOnSeveralLinesIsOneShortLine() {
        String caption = "سطر أول\nسطر ثان " + "كلمة ".repeat(80);
        var meta = client(true, printed(caption + "\nNA\nNA\n")).fetch("https://www.instagram.com/p/AbC/");

        assertThat(meta).isPresent();
        assertThat(meta.get().channelTitle()).isNull();
        assertThat(meta.get().durationSec()).isNull();
        assertThat(meta.get().title()).hasSizeLessThanOrEqualTo(200).startsWith("سطر أول سطر ثان كلمة").endsWith("…");
    }

    @Test
    void onlyTikTokInstagramAndFacebookAreAsked_andOffAsksNobody() {
        var on = client(true, printed("t\na\n1\n"));
        assertThat(on.fetch("https://www.youtube.com/watch?v=x")).isEmpty();
        assertThat(on.fetch("https://soundcloud.com/a/b")).isEmpty();
        assertThat(on.fetch("https://notfacebook.com/x")).isEmpty();
        assertThat(on.fetch("not a link")).isEmpty();
        assertThat(client(false, printed("t\na\n1\n")).fetch(TIKTOK)).isEmpty();
        assertThat(commands).isEmpty();

        assertThat(YtDlpLinkPreviewClient.isAsked("https://fb.watch/abc/")).isTrue();
        assertThat(YtDlpLinkPreviewClient.isAsked("https://m.facebook.com/watch/?v=1")).isTrue();
        assertThat(YtDlpLinkPreviewClient.isAsked("https://vm.tiktok.com/ZM1/")).isTrue();
    }

    @Test
    void aFailureOrNoYtDlpIsJustNoTitle() {
        assertThat(client(true, new CommandRunner.Output(1, "", "ERROR: login required")).fetch(TIKTOK)).isEmpty();
        assertThat(client(true, new CommandRunner.Output(-1, "", "")).fetch(TIKTOK)).isEmpty();
        assertThat(client(true, printed("NA\nNA\nNA\n")).fetch(TIKTOK)).isEmpty();
        CommandRunner missing = (command, timeout) -> {
            throw new IOException("Cannot run program");
        };
        assertThat(new YtDlpLinkPreviewClient(new LinkPictureProperties(true, "yt-dlp", Duration.ofSeconds(45)), missing)
                .fetch(TIKTOK)).isEmpty();
    }
}
