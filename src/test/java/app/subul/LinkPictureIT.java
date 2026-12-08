package app.subul;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import app.subul.application.catalog.LinkPictureFetcher;
import app.subul.application.catalog.LinkPictureService;

/**
 * Pictures for TikTok, Instagram and Facebook links (NEXT-TASKS N12, doc 38): fetched once, right after a clip with
 * such a link is saved, kept here, shown to users as the link's picture. yt-dlp itself is replaced by a mock.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
class LinkPictureIT extends IntegrationTest {

    @MockitoBean
    LinkPictureFetcher fetcher;

    @Autowired
    LinkPictureService service;

    static byte[] png(int w, int h) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    static String tiktok() {
        return "https://www.tiktok.com/@subul/video/" + ThreadLocalRandom.current().nextLong(1_000_000_000L, 9_000_000_000L);
    }

    static Map video(Res clip) {
        return (Map) clip.get("video");
    }

    /** The fetch runs on its own thread after the save: wait for it (at most 15 s). */
    static <T> T eventually(Supplier<T> value) throws InterruptedException {
        long end = System.currentTimeMillis() + 15_000;
        T v = value.get();
        while (v == null && System.currentTimeMillis() < end) {
            Thread.sleep(100);
            v = value.get();
        }
        return v;
    }

    ResponseEntity<byte[]> picture(String path) {
        return http.get().uri(path).retrieve().onStatus(s -> true, (q, s) -> { }).toEntity(byte[].class);
    }

    @Test
    void aTikTokClipGetsItsPictureRightAfterItIsSaved_andEveryClipWithThatLinkShowsIt() throws Exception {
        when(fetcher.fetch(anyString())).thenReturn(new LinkPictureFetcher.Picture(png(720, 1280)));
        String admin = newAdmin();
        long bab = newBab(admin, true);
        String link = tiktok();
        long clip = newClip(admin, link, 0, bab);

        String path = eventually(() -> (String) video(get("/api/v1/clips/" + clip)).get("thumbnailUrl"));
        assertThat(path).as("the picture arrived").matches("/api/v1/videos/\\d+/picture\\?v=\\d+");
        Map item = find((List) get("/api/v1/babs/" + slugOf(bab) + "/clips").get("items"), "id", (int) clip);
        assertThat(((Map) item.get("video")).get("thumbnailUrl")).isEqualTo(path);

        ResponseEntity<byte[]> image = picture(path);
        assertThat(image.getStatusCode().value()).isEqualTo(200);
        assertThat(image.getHeaders().getContentType()).isEqualTo(MediaType.IMAGE_JPEG);
        assertThat(image.getHeaders().getCacheControl()).contains("immutable");
        BufferedImage back = ImageIO.read(new ByteArrayInputStream(image.getBody()));
        assertThat(back.getWidth()).isEqualTo(450);
        assertThat(back.getHeight()).isEqualTo(800);

        // A second clip with the same link shows it at once: the link is not fetched again.
        long second = newClip(admin, link, 30, bab);
        assertThat(video(get("/api/v1/clips/" + second)).get("thumbnailUrl")).isEqualTo(path);
        Thread.sleep(500);
        // The link as the server stores it (https://tiktok.com/...): match its number. Links of other tests may be
        // fetched in the same run.
        verify(fetcher, times(1)).fetch(contains(link.substring(link.lastIndexOf('/') + 1)));
    }

    @Test
    void aYouTubeLinkIsNeverFetched_itHasItsOwnPicture() throws Exception {
        String admin = newAdmin();
        long clip = newClip(admin, youtube(newVideoId()), 0, newBab(admin, true));
        service.fetchWanted();
        verify(fetcher, never()).fetch(contains("youtube"));
        assertThat((String) video(get("/api/v1/clips/" + clip)).get("thumbnailUrl")).contains("i.ytimg.com");
    }

    @Test
    void aLinkThatGivesNoPicture_isCountedAndLeftAlone_untilItIsDueAgain() throws Exception {
        when(fetcher.fetch(anyString())).thenReturn(new LinkPictureFetcher.NoPicture("login required"));
        String admin = newAdmin();
        String code = unique("C");
        String link = "https://www.instagram.com/reel/" + code + "/";
        long clip = newClip(admin, link, 0, newBab(admin, true));
        long videoId = ((Number) video(get("/api/v1/clips/" + clip)).get("id")).longValue();

        Integer tries = eventually(() -> {
            int n = jdbc.sql("SELECT picture_tries FROM videos WHERE id = :id").param("id", videoId).query(Integer.class).single();
            return n > 0 ? n : null;
        });
        assertThat(tries).isEqualTo(1);

        service.fetchWanted();  // tried a moment ago: not due for 12 hours
        verify(fetcher, times(1)).fetch(contains(code));
        assertThat(video(get("/api/v1/clips/" + clip)).get("thumbnailUrl")).isNull();
        assertThat(picture("/api/v1/videos/" + videoId + "/picture").getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void theLinkPictureSwitch_coversAFetchedPictureToo() throws Exception {
        when(fetcher.fetch(anyString())).thenReturn(new LinkPictureFetcher.Picture(png(720, 1280)));
        String admin = newAdmin();
        Res created = post("/api/v1/admin/clips", Map.of("url", tiktok(), "title", "T", "useVideoPicture", false,
                "babIds", List.of(newBab(admin, true))), admin);
        assertThat(created.status()).as(created.toString()).isEqualTo(201);
        long clip = ((Number) ((Map) created.get("clip")).get("id")).longValue();

        String path = eventually(() -> (String) ((Map) ((Map) get("/api/v1/admin/clips/" + clip, admin).get("clip"))
                .get("video")).get("thumbnailUrl"));
        assertThat(path).as("the admin sees it beside the switch").startsWith("/api/v1/videos/");
        assertThat(video(get("/api/v1/clips/" + clip)).get("thumbnailUrl")).as("users get Subul's picture").isNull();
    }
}
