package app.subul;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** The read-only endpoints the app calls without signing in. */
@SuppressWarnings({"rawtypes", "unchecked"})
class PublicApiIT extends IntegrationTest {

    @Test
    void theLivenessCheckIsPublicAndLeavesTheDatabaseOut() {
        // N29: Render's health check and the keep-awake ping call it; it must not wake Neon's free database.
        Res res = get("/actuator/health/liveness");
        assertThat(res.status()).isEqualTo(200);
        assertThat(res.get("status")).isEqualTo("UP");
        assertThat(res.map()).doesNotContainKey("components");
    }

    @Test
    void remindersArePublicAndCarryTheConfiguredWording() {
        // A stale token must not matter here either: the app reads this on every start.
        Res res = get("/api/v1/reminders", "not-a-valid-token");
        assertThat(res.status()).isEqualTo(200);
        Map daily = (Map) res.get("daily");
        assertThat(daily.get("enabled")).isEqualTo(true);
        assertThat(daily.get("babSlug")).isNull(); // a different bab every day (N21)
        assertThat(daily.get("time")).isEqualTo("20:00");
        assertThat((List) daily.get("days")).containsExactly(1, 2, 3, 4, 5, 6, 7);
        assertThat((String) daily.get("title")).isNotBlank();
        assertThat((String) daily.get("body")).contains("{bab}"); // the phone puts the day's bab there
        Map suggest = (Map) res.get("suggest");
        assertThat((List) suggest.get("days")).containsExactly(2, 5);
        assertThat(suggest.get("time")).isEqualTo("21:00");
        // Short most days, medium mid-week (Tuesday), long at the end of the week (Friday).
        Map lengths = (Map) res.get("dailyLengths");
        assertThat(lengths.get("enabled")).isEqualTo(true);
        assertThat((List) lengths.get("mediumDays")).containsExactly(2);
        assertThat((List) lengths.get("longDays")).containsExactly(5);
        assertThat((String) lengths.get("shortBody")).contains("قصير");
        assertThat((String) lengths.get("mediumBody")).contains("متوسط");
        assertThat((String) lengths.get("longBody")).contains("الجمعة");
    }

    @Test
    void homeShowsOnlyPublishedAbwabInOrderWithPublishedClipCounts() {
        String admin = newAdmin();
        String second = unique("second"), first = unique("first"), hidden = unique("hidden");
        long secondId = newBab(admin, second, true, 2_000_002);
        long firstId = newBab(admin, first, true, 2_000_001);
        newBab(admin, hidden, false, 2_000_000);
        newClip(admin, youtube(newVideoId()), 0, firstId);
        long hiddenClip = newClip(admin, youtube(newVideoId()), 0, firstId);
        put("/api/v1/admin/clips/" + hiddenClip, Map.of("startSec", 0, "title", "Hidden", "published", false,
                "babIds", List.of(firstId)), admin);

        List home = get("/api/v1/babs").list();
        List<String> slugs = home.stream().map(b -> (String) ((Map) b).get("slug")).toList();

        assertThat(slugs).doesNotContain(hidden);
        assertThat(slugs.indexOf(first)).isLessThan(slugs.indexOf(second));
        assertThat(find(home, "slug", first).get("clipCount")).isEqualTo(1);
        assertThat(find(home, "slug", second).get("clipCount")).isEqualTo(0);
        assertThat(find(home, "slug", first)).containsOnlyKeys("id", "slug", "name", "description", "clipCount",
                "shortCount", "mediumCount", "longCount");
        assertThat(secondId).isPositive();
    }

    @Test
    void babPageListsPublishedClipsInOrderWithReadyLinks() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        String video = newVideoId();
        long a = newClip(admin, "https://youtu.be/" + video + "?si=share", 2040, bab);
        long b = newAudioClip(admin, "https://soundcloud.com/show/episode-1/?utm_source=x", 0, bab);

        Res page = get("/api/v1/babs/" + slugOf(bab) + "/clips");
        assertThat(page.status()).isEqualTo(200);
        assertThat(((Map) page.get("bab")).get("slug")).isEqualTo(slugOf(bab));
        List items = (List) page.get("items");
        assertThat(ids(items)).containsExactly(a, b);
        assertThat(((Map) items.get(0)).get("openUrl")).isEqualTo("https://www.youtube.com/watch?v=" + video + "&t=2040s");
        assertThat(((Map) items.get(1)).get("openUrl")).isEqualTo("https://soundcloud.com/show/episode-1");
        assertThat(((Map) items.get(0)).get("endSec")).isNull();
        assertThat(((Map) items.get(0)).get("source")).isNull();
        assertThat(page.get("nextCursor")).isNull();
    }

    @Test
    void babPagePaginatesWithACursor() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long c1 = newClip(admin, youtube(newVideoId()), 0, bab);
        long c2 = newClip(admin, youtube(newVideoId()), 0, bab);
        long c3 = newClip(admin, youtube(newVideoId()), 0, bab);
        String base = "/api/v1/babs/" + slugOf(bab) + "/clips";

        Res p1 = get(base + "?limit=2");
        assertThat(ids((List) p1.get("items"))).containsExactly(c1, c2);
        Res p2 = get(base + "?limit=2&cursor=" + p1.get("nextCursor"));
        assertThat(ids((List) p2.get("items"))).containsExactly(c3);
        assertThat(p2.get("nextCursor")).isNull();

        // limit is clamped to 1..100
        assertThat((List) get(base + "?limit=0").get("items")).hasSize(1);
        assertThat((List) get(base + "?limit=1000").get("items")).hasSize(3);
    }

    @Test
    void hiddenOrUnknownThingsAreNotFound() {
        String admin = newAdmin();
        long hiddenBab = newBab(admin, false);
        long publicBab = newBab(admin, true);
        long clip = newClip(admin, youtube(newVideoId()), 0, publicBab);
        put("/api/v1/admin/clips/" + clip, Map.of("startSec", 0, "title", "T", "published", false,
                "babIds", List.of(publicBab)), admin);

        assertThat(get("/api/v1/babs/" + slugOf(hiddenBab)).status()).isEqualTo(404);
        assertThat(get("/api/v1/babs/" + slugOf(hiddenBab) + "/clips").status()).isEqualTo(404);
        assertThat(get("/api/v1/babs/no-such-bab").status()).isEqualTo(404);
        assertThat(get("/api/v1/clips/" + clip).status()).isEqualTo(404);
        assertThat(get("/api/v1/clips/999999999").status()).isEqualTo(404);
        assertThat((List) get("/api/v1/babs/" + slugOf(publicBab) + "/clips").get("items")).isEmpty();
        // ...but the admin still sees the unpublished clip
        assertThat(get("/api/v1/admin/clips/" + clip, admin).get("published")).isEqualTo(false);
    }

    @Test
    void badParametersAreBadRequests() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        // Valid base64 ("not-a-cursor") that isn't one of our cursors.
        assertThat(get("/api/v1/babs/" + slugOf(bab) + "/clips?cursor=bm90LWEtY3Vyc29y").status()).isEqualTo(400);
        assertThat(get("/api/v1/babs/" + slugOf(bab) + "/clips?cursor=!!").status()).isEqualTo(400);
        assertThat(get("/api/v1/clips/abc").status()).isEqualTo(400);
        assertThat(get("/api/v1/babs/" + slugOf(bab) + "/clips?limit=ten").status()).isEqualTo(400);
    }

    @Test
    void errorsAreProblemJson() {
        Res r = get("/api/v1/babs/no-such-bab");
        assertThat(r.map()).containsEntry("status", 404).containsKey("detail");
    }

    @Test
    void oneClipAndItsSource() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long source = newSource(admin);
        String video = newVideoId();
        post("/api/v1/admin/videos/resolve", Map.of("url", youtube(video), "sourceId", source), admin);
        long clip = newClip(admin, youtube(video), 30, bab);

        Res one = get("/api/v1/clips/" + clip);
        assertThat(one.status()).isEqualTo(200);
        assertThat(((Map) one.get("source")).get("id")).isEqualTo((int) source);
        assertThat(((Map) one.get("video")).get("platform")).isEqualTo("youtube");
    }

    @Test
    void sourcesListAndSourcePageNewestFirst() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long source = newSource(admin);
        String v1 = newVideoId(), v2 = newVideoId();
        post("/api/v1/admin/videos/resolve", Map.of("url", youtube(v1), "sourceId", source), admin);
        post("/api/v1/admin/videos/resolve", Map.of("url", youtube(v2), "sourceId", source), admin);
        long older = newClip(admin, youtube(v1), 0, bab);
        long newer = newClip(admin, youtube(v2), 0, bab);
        long newest = newClip(admin, youtube(v2), 60, bab);

        assertThat(ids(get("/api/v1/sources").list())).contains(source);

        Res p1 = get("/api/v1/sources/" + source + "/clips?limit=2");
        assertThat(ids((List) p1.get("items"))).containsExactly(newest, newer);
        Res p2 = get("/api/v1/sources/" + source + "/clips?limit=2&cursor=" + p1.get("nextCursor"));
        assertThat(ids((List) p2.get("items"))).containsExactly(older);
        assertThat(p2.get("nextCursor")).isNull();

        assertThat(get("/api/v1/sources/999999999/clips").status()).isEqualTo(404);
    }

    @Test
    void clipsHaveAThumbnailAndSayWhetherTheyOpenAtTheirStart() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        String video = newVideoId();
        long n = System.nanoTime();
        long yt = newClip(admin, youtube(video), 90, bab);
        long facebook = newClip(admin, "https://web.facebook.com/watch/?v=" + n + "&rdid=x", 30, bab);
        long tiktok = newClip(admin, "https://www.tiktok.com/@u/video/" + n + "?_r=1&is_from_webapp=1", 30, bab);

        List items = (List) get("/api/v1/babs/" + slugOf(bab) + "/clips").get("items");
        Map ytClip = find(items, "id", (int) yt), facebookClip = find(items, "id", (int) facebook);
        Map tiktokClip = find(items, "id", (int) tiktok);

        // No YouTube API key in tests: the standard YouTube thumbnail is used (audit P1-2).
        assertThat(((Map) ytClip.get("video")).get("thumbnailUrl"))
                .isEqualTo("https://i.ytimg.com/vi/" + video + "/hqdefault.jpg");
        assertThat(ytClip.get("opensAtStart")).isEqualTo(true);
        // Facebook and TikTok links cannot carry the start, and the app is told so (audit P1-3).
        assertThat(facebookClip.get("openUrl")).isEqualTo("https://facebook.com/watch?v=" + n);
        assertThat(facebookClip.get("opensAtStart")).isEqualTo(false);
        assertThat(((Map) facebookClip.get("video")).get("thumbnailUrl")).isNull();
        assertThat(tiktokClip.get("openUrl")).isEqualTo("https://tiktok.com/@u/video/" + n);
        assertThat(tiktokClip.get("opensAtStart")).isEqualTo(false);

        Res resolved = post("/api/v1/admin/videos/resolve", Map.of("url", youtube(video)), admin);
        assertThat(((Map) resolved.get("video")).get("thumbnailUrl"))
                .isEqualTo("https://i.ytimg.com/vi/" + video + "/hqdefault.jpg");
    }

    @Test
    void onlyTheLaunchSitesAreAcceptedByDefault() {
        // application.yml: youtube, facebook, instagram, tiktok for video; soundcloud, spotify, YouTube Music for audio (audit P1-5).
        String admin = newAdmin();
        Res vimeo = post("/api/v1/admin/videos/resolve", Map.of("url", "https://vimeo.com/1"), admin);
        assertFieldError(vimeo, "url");
        Res instagram = post("/api/v1/admin/videos/resolve",
                Map.of("url", "https://www.instagram.com/reel/C" + System.nanoTime() + "/"), admin);
        assertThat(instagram.status()).isEqualTo(200);
    }
}
