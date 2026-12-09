package app.subul;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * A clip's two links: a video link (to watch) and an audio link (to listen to), at least one. Suggesting, reviewing
 * and adding clips with either, the sites each field accepts, and what the app gets to show a button per link.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
class AudioLinksIT extends IntegrationTest {

    static String soundcloud() {
        return "https://soundcloud.com/show/" + unique("episode");
    }

    static Map link(Map clip, int i) {
        return (Map) ((List) clip.get("links")).get(i);
    }

    @Test
    void theAppCanAskWhichSitesGoInWhichField() {
        Res r = get("/api/v1/link-sites", "not-a-valid-token");  // public: a stale token must not matter
        assertThat(r.status()).isEqualTo(200);
        assertThat((List) r.get("video")).contains("youtube.com", "facebook.com", "instagram.com", "tiktok.com")
                .doesNotContain("soundcloud.com");
        assertThat((List) r.get("audio")).containsExactly("soundcloud.com", "spotify.com", "music.youtube.com");
    }

    @Test
    void aUserCanSuggestAnAudioLinkAlone_andEachFieldTakesItsOwnSites() {
        String admin = newAdmin(), user = newUser();
        long bab = newBab(admin, true);
        String sound = soundcloud();

        Res ok = post("/api/v1/submissions", Map.of("audioUrl", sound + "#t=1:30", "babId", bab), user);
        assertThat(ok.status()).as(ok.toString()).isEqualTo(201);
        assertThat(ok.map()).containsEntry("audioUrl", sound + "#t=1:30").containsEntry("url", null)
                .containsEntry("startSec", 90);

        assertFieldError(post("/api/v1/submissions", Map.of("babId", bab), user), "url");
        assertFieldError(post("/api/v1/submissions", Map.of("url", " ", "audioUrl", "", "babId", bab), user), "url");
        // SoundCloud is an audio site, YouTube a video site, YouTube Music an audio site.
        assertFieldError(post("/api/v1/submissions", Map.of("url", sound, "babId", bab), user), "url");
        assertFieldError(post("/api/v1/submissions", Map.of("audioUrl", youtube(newVideoId()), "babId", bab), user), "audioUrl");
        assertFieldError(post("/api/v1/submissions", Map.of("url", "https://music.youtube.com/watch?v=" + newVideoId(),
                "babId", bab), user), "url");
        assertThat(post("/api/v1/submissions", Map.of("audioUrl", "https://music.youtube.com/watch?v=" + newVideoId(),
                "babId", bab), user).status()).isEqualTo(201);

        Res mine = get("/api/v1/me/submissions", user);
        assertThat((List) mine.get("items")).extracting(i -> ((Map) i).get("audioUrl")).contains(sound + "#t=1:30");
    }

    @Test
    void theAdminAddsTheVideoLinkWhileAccepting_andTheAppGetsAButtonPerLink() {
        String admin = newAdmin(), user = newUser();
        long bab = newBab(admin, true);
        String sound = soundcloud();
        String video = newVideoId();
        long id = post("/api/v1/submissions", Map.of("audioUrl", sound, "babId", bab, "startSec", 90, "endSec", 600),
                user).id();

        // Grouped under its audio link: there is no video link.
        Res queue = get("/api/v1/admin/submissions", admin);
        Map group = find(queue.list(), "videoKey", "other:" + sound);
        assertThat(group).isNotNull();
        assertThat((List) group.get("items")).hasSize(1);

        Res accepted = post("/api/v1/admin/submissions/" + id + "/accept",
                Map.of("title", "عنوان", "url", "https://youtu.be/" + video), admin);
        assertThat(accepted.status()).as(accepted.toString()).isEqualTo(200);
        long clipId = ((Number) accepted.get("clipId")).longValue();

        Map clip = get("/api/v1/clips/" + clipId).map();
        // The video link is the main one: its link and picture are the clip's.
        assertThat(clip.get("openUrl")).isEqualTo("https://www.youtube.com/watch?v=" + video + "&t=90s");
        assertThat(((Map) clip.get("video")).get("thumbnailUrl")).isEqualTo("https://i.ytimg.com/vi/" + video + "/hqdefault.jpg");
        assertThat((List) clip.get("links")).hasSize(2);
        assertThat(link(clip, 0)).containsEntry("kind", "video").containsEntry("site", "youtube")
                .containsEntry("url", youtube(video)).containsEntry("opensAtStart", true);
        assertThat(link(clip, 1)).containsEntry("kind", "audio").containsEntry("site", "soundcloud")
                .containsEntry("url", sound).containsEntry("openUrl", sound + "#t=1:30").containsEntry("opensAtStart", true);
        assertThat(clip.get("length")).isEqualTo("medium");  // 90 s to 10 min
    }

    @Test
    void anAudioOnlyClipOpensItsAudioLink() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        String spotify = "https://open.spotify.com/episode/" + unique("ep");
        long clipId = newAudioClip(admin, spotify, 120, bab);

        Map clip = get("/api/v1/clips/" + clipId).map();
        assertThat(clip.get("openUrl")).isEqualTo(spotify);
        assertThat(clip.get("opensAtStart")).isEqualTo(false);  // Spotify links cannot carry a time
        assertThat((List) clip.get("links")).hasSize(1);
        assertThat(link(clip, 0)).containsEntry("kind", "audio").containsEntry("site", "spotify");

        Map listed = (Map) ((List) get("/api/v1/babs/" + slugOf(bab) + "/clips").get("items")).get(0);
        assertThat((List) listed.get("links")).hasSize(1);
    }

    @Test
    void aYouTubeVideoCanAlsoBeTheAudioLink_inYouTubeMusic() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        String video = newVideoId();
        Res r = post("/api/v1/admin/clips", Map.of("url", youtube(video), "audioUrl", "https://music.youtube.com/watch?v=" + video,
                "startSec", 60, "endSec", 300, "title", "T", "babIds", List.of(bab)), admin);
        assertThat(r.status()).as(r.toString()).isEqualTo(201);

        Map clip = (Map) r.get("clip");
        assertThat(link(clip, 0)).containsEntry("site", "youtube")
                .containsEntry("openUrl", "https://www.youtube.com/watch?v=" + video + "&t=60s");
        assertThat(link(clip, 1)).containsEntry("site", "youtube-music")
                .containsEntry("url", "https://music.youtube.com/watch?v=" + video)
                .containsEntry("openUrl", "https://music.youtube.com/watch?v=" + video)
                .containsEntry("opensAtStart", false);
        Integer rows = jdbc.sql("SELECT COUNT(*) FROM videos WHERE external_id = :id").param("id", video)
                .query(Integer.class).single();
        assertThat(rows).isEqualTo(1);  // one row, used twice
    }

    @Test
    void theEditorAddsChangesAndRemovesLinks_butKeepsOne() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        String video = newVideoId();
        String sound = soundcloud();
        long clipId = newClip(admin, youtube(video), 0, bab);
        Map<String, Object> base = Map.of("startSec", 0, "title", "T", "published", true, "babIds", List.of(bab),
                "length", "long");

        Res added = put("/api/v1/admin/clips/" + clipId, with(base, "audioUrl", sound), admin);
        assertThat(added.status()).as(added.toString()).isEqualTo(200);
        assertThat((List) ((Map) added.get("clip")).get("links")).hasSize(2);

        // No link fields: both kept.
        Res kept = put("/api/v1/admin/clips/" + clipId, base, admin);
        assertThat((List) ((Map) kept.get("clip")).get("links")).hasSize(2);

        Res audioOnly = put("/api/v1/admin/clips/" + clipId, with(base, "url", ""), admin);
        Map clip = (Map) audioOnly.get("clip");
        assertThat((List) clip.get("links")).hasSize(1);
        assertThat(clip.get("openUrl")).isEqualTo(sound);

        assertFieldError(put("/api/v1/admin/clips/" + clipId, with(base, "audioUrl", ""), admin), "url");
        assertFieldError(put("/api/v1/admin/clips/" + clipId, with(base, "audioUrl", youtube(video)), admin), "audioUrl");
    }

    @Test
    void attachingASuggestionGivesTheClipTheAudioLinkItLacked() {
        String admin = newAdmin(), user = newUser();
        long bab = newBab(admin, true);
        long other = newBab(admin, true);
        String video = newVideoId();
        String sound = soundcloud();
        long clipId = newClip(admin, youtube(video), 0, bab);
        long id = post("/api/v1/submissions", Map.of("url", "https://youtu.be/" + video, "audioUrl", sound, "babId", other),
                user).id();

        Map group = find(get("/api/v1/admin/submissions", admin).list(), "videoKey", "youtube:" + video);
        assertThat((List) group.get("existingClips")).extracting(c -> ((Number) ((Map) c).get("clipId")).longValue())
                .containsExactly(clipId);

        // The review page shows each clip we have from that link with its minutes, abwab and state (doc 41).
        Map known = (Map) ((List) get("/api/v1/admin/submissions/" + id, admin).map().get("existingClips")).get(0);
        assertThat(known).containsEntry("startSec", 0).containsEntry("endSec", null).containsEntry("published", true)
                .containsKey("durationSec");
        assertThat((List) known.get("babs")).hasSize(1);

        Res accepted = post("/api/v1/admin/submissions/" + id + "/accept", Map.of("existingClipId", clipId), admin);
        assertThat(accepted.status()).as(accepted.toString()).isEqualTo(200);

        Map clip = get("/api/v1/clips/" + clipId).map();
        assertThat((List) clip.get("links")).hasSize(2);
        assertThat(link(clip, 1)).containsEntry("url", sound);
    }

    @Test
    void theSameEpisodeUnderAnotherLink_isAttachedToTheClipTheAdminFoundBySearch() {
        String admin = newAdmin(), user = newUser();
        long bab = newBab(admin, true);
        long other = newBab(admin, true);
        long clipId = newClip(admin, youtube(newVideoId()), 0, bab);  // YouTube only
        String sound = soundcloud();
        long id = post("/api/v1/submissions", Map.of("audioUrl", sound, "babId", other), user).id();  // no link in common
        assertThat((List) get("/api/v1/admin/submissions/" + id, admin).map().get("existingClips")).isEmpty();

        Res accepted = post("/api/v1/admin/submissions/" + id + "/accept", Map.of("existingClipId", clipId), admin);
        assertThat(accepted.status()).as(accepted.toString()).isEqualTo(200);
        Map clip = get("/api/v1/clips/" + clipId).map();
        assertThat((List) clip.get("links")).hasSize(2);
        assertThat(link(clip, 1)).containsEntry("url", sound);

        // A second video link would replace nothing: still refused (SubmissionIT.reviewErrorsNameTheBadField too).
        long video = submit(user, youtube(newVideoId()), bab);
        assertFieldError(post("/api/v1/admin/submissions/" + video + "/accept", Map.of("existingClipId", clipId), admin),
                "existingClipId");
    }

    @Test
    void anAudioSuggestionFindsTheClipThatHasItsAudioLink() {
        String admin = newAdmin(), user = newUser();
        long bab = newBab(admin, true);
        String sound = soundcloud();
        long clipId = newAudioClip(admin, sound, 0, bab);
        post("/api/v1/submissions", Map.of("audioUrl", sound, "babId", bab), user);

        Map group = find(get("/api/v1/admin/submissions", admin).list(), "videoKey", "other:" + sound);
        assertThat((List) group.get("existingClips")).extracting(c -> ((Number) ((Map) c).get("clipId")).longValue())
                .containsExactly(clipId);
    }

    @Test
    void thePictureIsTheYouTubeOneWhenThereIsOne_elseTheAudioArtwork() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        String sound = soundcloud();
        String artwork = "https://i1.sndcdn.com/artworks-" + unique("a") + "-t500x500.jpg";
        long audioOnly = newAudioClip(admin, sound, 0, bab);
        // What the SoundCloud preview stores when the link is added (previews are off in tests).
        jdbc.sql("UPDATE videos SET thumbnail_url = :t WHERE url = :u").param("t", artwork).param("u", sound).update();

        assertThat(((Map) get("/api/v1/clips/" + audioOnly).get("video")).get("thumbnailUrl")).isEqualTo(artwork);

        // A video site with no picture (Facebook) beside it: the audio artwork still shows.
        long facebook = ((Number) ((Map) post("/api/v1/admin/clips", Map.of("url", "https://facebook.com/watch?v=" + unique("f"),
                "audioUrl", sound, "title", "T", "length", "long", "babIds", List.of(bab)), admin).get("clip")).get("id")).longValue();
        assertThat(((Map) get("/api/v1/clips/" + facebook).get("video")).get("thumbnailUrl")).isEqualTo(artwork);

        // With a YouTube link, the YouTube picture wins.
        String video = newVideoId();
        long both = ((Number) ((Map) post("/api/v1/admin/clips", Map.of("url", youtube(video), "audioUrl", sound,
                "title", "T", "length", "long", "babIds", List.of(bab)), admin).get("clip")).get("id")).longValue();
        assertThat(((Map) get("/api/v1/clips/" + both).get("video")).get("thumbnailUrl"))
                .isEqualTo("https://i.ytimg.com/vi/" + video + "/hqdefault.jpg");
    }

    private static Map<String, Object> with(Map<String, Object> base, String key, Object value) {
        Map<String, Object> m = new java.util.HashMap<>(base);
        m.put(key, value);
        return m;
    }
}
