package app.subul;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * «استخدم صورة الفيديو»: a clip shows its link's picture unless an admin switches it off. Users then get no picture
 * (the app shows Subul's own); the admin still sees the link's picture, to show it beside the switch.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
class ClipPictureIT extends IntegrationTest {

    static String picture(String video) {
        return "https://i.ytimg.com/vi/" + video + "/hqdefault.jpg";
    }

    static Object thumbnail(Map clip) {
        return ((Map) clip.get("video")).get("thumbnailUrl");
    }

    @Test
    void aNewClipShowsItsLinkPicture_unlessTheAdminSwitchesItOff() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        String on = newVideoId(), off = newVideoId();

        long shown = ((Number) ((Map) post("/api/v1/admin/clips", Map.of("url", youtube(on), "title", "T",
                "length", "short", "babIds", List.of(bab)), admin).get("clip")).get("id")).longValue();
        Map clip = get("/api/v1/clips/" + shown).map();
        assertThat(clip).containsEntry("useVideoPicture", true);
        assertThat(thumbnail(clip)).isEqualTo(picture(on));

        Res created = post("/api/v1/admin/clips", Map.of("url", youtube(off), "title", "T", "length", "short",
                "useVideoPicture", false, "babIds", List.of(bab)), admin);
        assertThat(created.status()).as(created.toString()).isEqualTo(201);
        Map adminView = (Map) created.get("clip");
        long hidden = ((Number) adminView.get("id")).longValue();
        // The admin keeps the picture, to show it in the editor beside the switch.
        assertThat(adminView).containsEntry("useVideoPicture", false);
        assertThat(thumbnail(adminView)).isEqualTo(picture(off));
        assertThat(thumbnail((Map) get("/api/v1/admin/clips/" + hidden, admin).get("clip"))).isEqualTo(picture(off));

        // Users get no picture: the clip, its bab's list and its source's list all agree.
        Map forUsers = get("/api/v1/clips/" + hidden).map();
        assertThat(forUsers).containsEntry("useVideoPicture", false);
        assertThat(thumbnail(forUsers)).isNull();
        Map inBab = find((List) get("/api/v1/babs/" + slugOf(bab) + "/clips").get("items"), "id", (int) hidden);
        assertThat(thumbnail(inBab)).isNull();
        Map shownInBab = find((List) get("/api/v1/babs/" + slugOf(bab) + "/clips").get("items"), "id", (int) shown);
        assertThat(thumbnail(shownInBab)).isEqualTo(picture(on));
    }

    @Test
    void theEditorTurnsItBackOn_andLeavesItAsItIsWhenNotSent() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        String video = newVideoId();
        long id = ((Number) ((Map) post("/api/v1/admin/clips", Map.of("url", youtube(video), "title", "T",
                "length", "short", "useVideoPicture", false, "babIds", List.of(bab)), admin).get("clip")).get("id"))
                .longValue();
        Map<String, Object> edit = new HashMap<>(Map.of("startSec", 0, "title", "T2", "published", true,
                "babIds", List.of(bab)));

        // Not sent: stays off.
        assertThat(put("/api/v1/admin/clips/" + id, edit, admin).status()).isEqualTo(200);
        assertThat(get("/api/v1/clips/" + id).map()).containsEntry("useVideoPicture", false).containsEntry("title", "T2");

        edit.put("useVideoPicture", true);
        Res on = put("/api/v1/admin/clips/" + id, edit, admin);
        assertThat(on.status()).as(on.toString()).isEqualTo(200);
        assertThat(thumbnail(get("/api/v1/clips/" + id).map())).isEqualTo(picture(video));
    }

    @Test
    void acceptingASuggestionCanSwitchItOff() {
        String admin = newAdmin(), user = newUser();
        long bab = newBab(admin, true);
        String video = newVideoId();
        long submission = submit(user, youtube(video), bab);

        Res accepted = post("/api/v1/admin/submissions/" + submission + "/accept",
                Map.of("title", "عنوان", "length", "short", "useVideoPicture", false), admin);
        assertThat(accepted.status()).as(accepted.toString()).isEqualTo(200);
        long clipId = ((Number) accepted.get("clipId")).longValue();

        Map clip = get("/api/v1/clips/" + clipId).map();
        assertThat(clip).containsEntry("useVideoPicture", false);
        assertThat(thumbnail(clip)).isNull();
    }

    @Test
    void clipsFromBeforeTheSwitchShowTheirPicture() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        String video = newVideoId();
        long id = newClip(admin, youtube(video), 0, bab);

        Integer off = jdbc.sql("SELECT count(*) FROM clips WHERE id = :id AND NOT use_video_picture").param("id", id)
                .query(Integer.class).single();
        assertThat(off).isZero();
        assertThat(thumbnail(get("/api/v1/clips/" + id).map())).isEqualTo(picture(video));
    }
}
