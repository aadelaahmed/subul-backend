package app.subul;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * The admin's search over abwab and clips (NEXT-TASKS N8): admin only, hidden ones included and marked, Arabic
 * spelling differences ignored, a pasted link finds its clip, at most `limit` of each kind with the totals.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
class AdminSearchIT extends IntegrationTest {

    /** The query as typed: the test client encodes the URL itself (encoding it here would encode it twice). */
    static String q(String query) {
        return "/api/v1/admin/search?q=" + query;
    }

    long bab(String admin, String name, String description, boolean published) {
        Map<String, Object> body = new HashMap<>(Map.of("slug", unique("bab"), "name", name, "sortOrder", 0,
                "published", published));
        body.put("description", description);
        Res r = post("/api/v1/admin/babs", body, admin);
        assertThat(r.status()).as(r.toString()).isEqualTo(201);
        return r.id();
    }

    long clip(String admin, String video, String title, String summary, boolean published, long babId) {
        Map<String, Object> body = new HashMap<>(Map.of("url", youtube(video), "title", title, "length", "short",
                "published", published, "babIds", List.of(babId)));
        body.put("summary", summary);
        Res r = post("/api/v1/admin/clips", body, admin);
        assertThat(r.status()).as(r.toString()).isEqualTo(201);
        return ((Number) ((Map) r.get("clip")).get("id")).longValue();
    }

    @Test
    void onlyAnAdminCanSearch() {
        assertThat(get(q("x")).status()).isEqualTo(401);
        assertThat(get(q("x"), newUser()).status()).isEqualTo(403);
        assertThat(get(q("x"), newAdmin()).status()).isEqualTo(200);
    }

    @Test
    void findsAbwabByNameOrSentence_ignoringHamzaTaMarbutaAndTashkeel_hiddenOnesToo() {
        String admin = newAdmin();
        String tag = unique("t");
        long shown = bab(admin, "الإستقامة " + tag, "للي بيبدأ كويس وبعدين بيفتر", true);
        long hidden = bab(admin, "التَّوبة " + tag, "للي وقع في ذنب", false);

        Res byName = get(q("الاستقامه " + tag), admin);
        assertThat(byName.status()).as(byName.toString()).isEqualTo(200);
        assertThat(ids((List) byName.get("abwab"))).containsExactly(shown);
        assertThat(byName.get("abwabTotal")).isEqualTo(1);

        Res hiddenOne = get(q("التوبه " + tag), admin);
        Map found = find((List) hiddenOne.get("abwab"), "id", (int) hidden);
        assertThat(found).as(hiddenOne.toString()).isNotNull().containsEntry("published", false);

        // The situation sentence, any word order.
        assertThat(ids((List) get(q(tag + " ذنب"), admin).get("abwab"))).containsExactly(hidden);
    }

    @Test
    void findsClipsByTitleSummaryOrPastedLink_withTheirAbwab_hiddenOnesMarked() {
        String admin = newAdmin();
        String tag = unique("c");
        long babId = bab(admin, "باب " + tag, null, true);
        String video = newVideoId();
        long hidden = clip(admin, video, "محاسبة النفس قبل النوم " + tag, "دقائق كل ليلة", false, babId);

        Res byTitle = get(q("محاسبه " + tag), admin);
        assertThat(byTitle.status()).as(byTitle.toString()).isEqualTo(200);
        Map hit = (Map) ((List) byTitle.get("clips")).get(0);
        assertThat(((Map) hit.get("clip")).get("id")).isEqualTo((int) hidden);
        assertThat(hit).containsEntry("published", false);
        assertThat((List<Map>) hit.get("babs")).singleElement()
                .satisfies(b -> assertThat(b).containsEntry("id", (int) babId).containsEntry("name", "باب " + tag)
                        .containsEntry("published", true));

        assertThat(ids(clipsOf(get(q("ليلة " + tag), admin)))).containsExactly(hidden);
        // A pasted link in another form finds it by the video's id; so do the clip's digits.
        assertThat(ids(clipsOf(get(q("https://youtu.be/" + video + "?t=75"), admin)))).containsExactly(hidden);
        assertThat(ids(clipsOf(get(q(Long.toString(hidden)), admin)))).contains(hidden);
    }

    @Test
    void similarTitles_findTheClipALinkMayBelongTo_adminOnly() {
        String admin = newAdmin();
        String tag = unique("s");
        long babId = bab(admin, "باب " + tag, null, true);
        long clipId = clip(admin, newVideoId(), "محاسبة النفس قبل النوم " + tag, null, true, babId);
        // As typed: the test client encodes the URL itself (see q()).
        String url = "/api/v1/admin/search/similar?title=محاسبه النفس قبل النوم " + tag + " - بودكاست";

        Res found = get(url, admin);
        assertThat(found.status()).as(found.toString()).isEqualTo(200);
        assertThat(found.list()).extracting(h -> ((Number) ((Map) ((Map) h).get("clip")).get("id")).longValue())
                .contains(clipId);
        assertThat(get(url, newUser()).status()).isEqualTo(403);
        assertThat(get("/api/v1/admin/search/similar?title=x", admin).list()).isEmpty();
    }

    @Test
    void returnsAtMostLimitOfEach_withTheTotals_titleMatchesFirst() {
        String admin = newAdmin();
        String tag = unique("l");
        long babId = bab(admin, "باب " + tag, null, true);
        long inSummary = clip(admin, newVideoId(), "مقطع أول", "عن الصبر " + tag, true, babId);
        long inTitle1 = clip(admin, newVideoId(), "الصبر " + tag, null, true, babId);
        long inTitle2 = clip(admin, newVideoId(), "الصبر الجميل " + tag, null, true, babId);

        Res all = get(q(tag) + "&limit=50", admin);
        assertThat(ids(clipsOf(all))).containsExactly(inTitle2, inTitle1, inSummary);
        Res two = get(q(tag) + "&limit=2", admin);
        assertThat(ids(clipsOf(two))).containsExactly(inTitle2, inTitle1);
        assertThat(two.get("clipsTotal")).isEqualTo(3);
    }

    @Test
    void aQueryIsRequired_andAtMost100Characters() {
        String admin = newAdmin();
        assertFieldError(get("/api/v1/admin/search", admin), "q");
        assertFieldError(get(q("   "), admin), "q");
        assertFieldError(get(q("ا".repeat(101)), admin), "q");
    }

    static List clipsOf(Res r) {
        return ((List<Map>) r.get("clips")).stream().map(h -> h.get("clip")).toList();
    }
}
