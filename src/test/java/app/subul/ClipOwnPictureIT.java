package app.subul;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * A clip's own picture (NEXT-TASKS N12, doc 38): an admin uploads it for a clip whose site gives none (TikTok,
 * Instagram, Facebook); users see it in the bab and on the clip; phones load it from the server and may keep it for
 * good, because a new picture gets a new address. (The link-picture switch is {@link ClipPictureIT}.)
 */
@SuppressWarnings({"rawtypes", "unchecked"})
class ClipOwnPictureIT extends IntegrationTest {

    static byte[] png(int w, int h) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    static String tiktok() {
        return "https://www.tiktok.com/@subul/video/" + ThreadLocalRandom.current().nextLong(1_000_000_000L, 9_000_000_000L);
    }

    /** Sends [body] as the raw request body, the way the app uploads a picture. */
    Res upload(long clipId, byte[] body, String contentType, String token) {
        var spec = http.method(HttpMethod.PUT).uri("/api/v1/admin/clips/" + clipId + "/picture")
                .header("CF-Connecting-IP", clientAddress)
                .accept(MediaType.APPLICATION_JSON, MediaType.APPLICATION_PROBLEM_JSON)
                .contentType(MediaType.parseMediaType(contentType))
                .body(body);
        if (token != null) {
            spec = spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        ResponseEntity<Object> r = spec.retrieve().onStatus(s -> true, (q, s) -> { }).toEntity(Object.class);
        return new Res(r.getStatusCode().value(), r.getBody());
    }

    ResponseEntity<byte[]> picture(String path) {
        return http.get().uri(path).retrieve().onStatus(s -> true, (q, s) -> { }).toEntity(byte[].class);
    }

    static String ownPicture(Res adminClip) {
        return (String) ((Map) adminClip.get("clip")).get("ownPicture");
    }

    @Test
    void anAdminGivesATikTokClipAPicture_usersSeeIt_andPhonesMayKeepItForGood() throws IOException {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long clip = newClip(admin, tiktok(), 0, bab);

        Res set = upload(clip, png(2000, 1000), "image/png", admin);
        assertThat(set.status()).as(set.toString()).isEqualTo(200);
        String path = ownPicture(set);
        assertThat(path).matches("/api/v1/clips/" + clip + "/picture\\?v=\\d+");

        // Users see it on the clip and in the bab's list.
        assertThat(get("/api/v1/clips/" + clip).get("ownPicture")).isEqualTo(path);
        Map item = find((List) get("/api/v1/babs/" + slugOf(bab) + "/clips").get("items"), "id", (int) clip);
        assertThat(item).isNotNull().containsEntry("ownPicture", path);

        // The picture itself: a JPEG the server made, at most 800 px a side, kept by phones for a year.
        ResponseEntity<byte[]> image = picture(path);
        assertThat(image.getStatusCode().value()).isEqualTo(200);
        assertThat(image.getHeaders().getContentType()).isEqualTo(MediaType.IMAGE_JPEG);
        assertThat(image.getHeaders().getCacheControl()).contains("immutable").contains("max-age=31536000");
        BufferedImage back = ImageIO.read(new ByteArrayInputStream(image.getBody()));
        assertThat(back.getWidth()).isEqualTo(800);
        assertThat(back.getHeight()).isEqualTo(400);

        // Without its version (or with an old one) it may change: phones ask again.
        assertThat(picture("/api/v1/clips/" + clip + "/picture").getHeaders().getCacheControl()).contains("no-cache");
    }

    @Test
    void aNewPictureHasANewAddress_andRemovingItBringsTheLinkPictureBack() throws IOException {
        String admin = newAdmin();
        long clip = newClip(admin, youtube(newVideoId()), 0, newBab(admin, true));
        String first = ownPicture(upload(clip, png(300, 200), "image/png", admin));

        // Sent as image/jpeg though it is a PNG, as some phones label files: the server reads what it is.
        String second = ownPicture(upload(clip, png(200, 300), "image/jpeg", admin));
        assertThat(second).isNotNull().isNotEqualTo(first);

        Res removed = delete("/api/v1/admin/clips/" + clip + "/picture", admin);
        assertThat(removed.status()).as(removed.toString()).isEqualTo(200);
        assertThat(ownPicture(removed)).isNull();
        Map users = get("/api/v1/clips/" + clip).map();
        assertThat(users.get("ownPicture")).isNull();
        assertThat((String) ((Map) users.get("video")).get("thumbnailUrl")).contains("i.ytimg.com");
        assertThat(picture(second).getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void theOwnPictureShowsEvenWithTheLinkPictureSwitchedOff() throws IOException {
        String admin = newAdmin();
        Res created = post("/api/v1/admin/clips", Map.of("url", youtube(newVideoId()), "title", "T", "length", "short",
                "useVideoPicture", false, "babIds", List.of(newBab(admin, true))), admin);
        assertThat(created.status()).as(created.toString()).isEqualTo(201);
        long clip = ((Number) ((Map) created.get("clip")).get("id")).longValue();
        String path = ownPicture(upload(clip, png(300, 200), "image/png", admin));

        Map users = get("/api/v1/clips/" + clip).map();
        assertThat(users).containsEntry("ownPicture", path).containsEntry("useVideoPicture", false);
        assertThat(((Map) users.get("video")).get("thumbnailUrl")).isNull();
    }

    @Test
    void onlyAnAdmin_onlyAPicture_onlyAnExistingClip() throws IOException {
        String admin = newAdmin();
        long clip = newClip(admin, tiktok(), 0, newBab(admin, true));
        byte[] image = png(100, 100);

        assertThat(upload(clip, image, "image/png", null).status()).isEqualTo(401);
        assertThat(upload(clip, image, "image/png", newUser()).status()).isEqualTo(403);
        assertThat(delete("/api/v1/admin/clips/" + clip + "/picture", newUser()).status()).isEqualTo(403);

        assertFieldError(upload(clip, "not a picture".getBytes(), "image/png", admin), "picture");
        assertFieldError(upload(clip, new byte[0], "image/png", admin), "picture");
        assertThat(upload(999_999_999L, image, "image/png", admin).status()).isEqualTo(404);
        assertThat(delete("/api/v1/admin/clips/999999999/picture", admin).status()).isEqualTo(404);

        // A clip without a picture of its own: nothing to serve.
        assertThat(get("/api/v1/clips/" + clip).get("ownPicture")).isNull();
        assertThat(picture("/api/v1/clips/" + clip + "/picture").getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void deletingTheClipDeletesItsPicture() throws IOException {
        String admin = newAdmin();
        long clip = newClip(admin, tiktok(), 0, newBab(admin, true));
        String path = ownPicture(upload(clip, png(100, 100), "image/png", admin));
        assertThat(picture(path).getStatusCode().value()).isEqualTo(200);

        assertThat(delete("/api/v1/admin/clips/" + clip, admin).status()).isEqualTo(204);

        assertThat(picture(path).getStatusCode().value()).isEqualTo(404);
        assertThat(jdbc.sql("SELECT count(*) FROM clip_pictures WHERE clip_id = :id").param("id", clip)
                .query(Long.class).single()).isZero();
    }

    @Test
    void theAdminsViewsCarryItToo_hiddenBabIncluded() throws IOException {
        String admin = newAdmin();
        long bab = newBab(admin, false);
        long clip = newClip(admin, tiktok(), 0, bab);
        String path = ownPicture(upload(clip, png(100, 100), "image/png", admin));

        assertThat(ownPicture(get("/api/v1/admin/clips/" + clip, admin))).isEqualTo(path);
        List<Map> ranked = (List) get("/api/v1/admin/babs/" + bab + "/clips", admin).body();
        assertThat(ranked).extracting(r -> ((Map) r.get("clip")).get("ownPicture")).containsExactly(path);
    }
}
