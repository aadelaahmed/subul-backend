package app.subul.application.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import app.subul.domain.DomainException;
import app.subul.domain.catalog.Bab;
import app.subul.domain.catalog.ClipView;
import app.subul.domain.catalog.RankedClip;

class SearchServiceTest {

    final BabRepository babs = mock(BabRepository.class);
    final ClipRepository clips = mock(ClipRepository.class);
    final SearchService service = new SearchService(babs, clips);

    static Bab bab(long id, String name, String description, boolean published) {
        return new Bab(id, "bab-" + id, name, description, (int) id, published, 0, 0, 0);
    }

    static RankedClip clip(long id, String title, String summary, String source, String video, boolean published) {
        ClipView view = new ClipView(id, title, summary, 0, 60, "https://www.youtube.com/watch?v=" + video, true, "short",
                new ClipView.VideoInfo(id, "youtube", "حلقة " + id, "قناة وعي", 3600, null),
                source == null ? null : new ClipView.SourceInfo(1, source),
                List.of(new ClipView.Link("video", "youtube", "https://www.youtube.com/watch?v=" + video,
                        "https://www.youtube.com/watch?v=" + video, true)));
        return new RankedClip(view, id, published, false, id, null);
    }

    @BeforeEach
    void data() {
        when(babs.findAll()).thenReturn(List.of(
                bab(1, "التوبة", "للي وقع في ذنب", true),
                bab(2, "الصبر", "للي عنده ابتلاء", false)));
        when(clips.all()).thenReturn(List.of( // newest first, as the repository gives them
                clip(13, "عن الحياة", "الصبر عند الصدمة الأولى", null, "AAAAAAAAAA3", true),
                clip(12, "الصبر الجميل", null, "دروس المسجد", "AAAAAAAAAA2", false),
                clip(11, "إزاي تسيبها على ربنا", "التوكل", "بودكاست وعي", "AAAAAAAAAA1", true)));
        when(clips.babIdsByClip()).thenReturn(Map.of(12L, List.of(1L, 2L, 99L), 13L, List.of(2L)));
    }

    @Test
    void aBlankQueryIsRefusedOnQ() {
        assertThatThrownBy(() -> service.search("  ", 20)).isInstanceOfSatisfying(DomainException.class,
                e -> assertThat(e.fieldErrors()).containsKey("q"));
        assertThatThrownBy(() -> service.search(null, 20)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> service.search("ا".repeat(101), 20)).isInstanceOf(DomainException.class);
    }

    @Test
    void hiddenOnesAreFoundAndMarked_withTheAbwabEachClipIsIn() {
        SearchService.Result r = service.search("الصَّبر", 20);
        assertThat(r.abwab()).extracting(Bab::id).containsExactly(2L);
        assertThat(r.abwab().get(0).published()).isFalse();
        // The title match first, then the summary match; an unknown bab id is skipped.
        assertThat(r.clips()).extracting(h -> h.clip().id()).containsExactly(12L, 13L);
        SearchService.ClipHit hidden = r.clips().get(0);
        assertThat(hidden.published()).isFalse();
        assertThat(hidden.babs()).containsExactly(new SearchService.BabRef(1, "التوبة", true),
                new SearchService.BabRef(2, "الصبر", false));
        assertThat(r.clipsTotal()).isEqualTo(2);
    }

    @Test
    void sourcesChannelsLinksAndIdsMatchToo() {
        assertThat(service.search("وعي بودكاست", 20).clips()).extracting(h -> h.clip().id()).containsExactly(11L);
        assertThat(service.search("قناة", 20).clipsTotal()).isEqualTo(3);
        assertThat(service.search("https://youtu.be/AAAAAAAAAA2?t=75", 20).clips())
                .extracting(h -> h.clip().id()).containsExactly(12L);
        assertThat(service.search("11", 20).clips()).extracting(h -> h.clip().id()).contains(11L);
    }

    @Test
    void atMostLimitOfEach_withTheTotals() {
        SearchService.Result r = service.search("قناة", 2);
        assertThat(r.clips()).hasSize(2);
        assertThat(r.clipsTotal()).isEqualTo(3);
        assertThat(r.query()).isEqualTo("قناة");
    }

    @Test
    void similarTitles_findTheSameEpisodeUnderAnotherLink_bestFirst() {
        // A SoundCloud track titled like the clip (punctuation and spelling aside): clip 11 by its own title.
        assertThat(service.similar("إزاى تسيبها على ربّنا | بودكاست وعي", 3)).extracting(h -> h.clip().id())
                .containsExactly(11L);
        // Or by its video's title («حلقة 12»).
        assertThat(service.similar("حلقة ١٢ من بودكاست", 3)).extracting(h -> h.clip().id()).containsExactly(12L);
        SearchService.ClipHit hit = service.similar("حلقة 12", 3).get(0);
        assertThat(hit.published()).isFalse();
        assertThat(hit.babs()).extracting(SearchService.BabRef::name).containsExactly("التوبة", "الصبر");
    }

    @Test
    void similarTitles_needTwoSharedWordsAndMostOfTheShorterTitle() {
        assertThat(service.similar("الصبر", 3)).isEmpty();
        assertThat(service.similar("على من في", 3)).isEmpty();  // common words only
        assertThat(service.similar("كلام عن الأخلاق الحسنة", 3)).isEmpty();
        assertThat(service.similar(null, 3)).isEmpty();
        assertThat(SearchService.overlap(java.util.Set.of("a1", "b1", "c1", "d1"), java.util.Set.of("a1", "b1", "x", "y"))).isZero();
        assertThat(SearchService.overlap(java.util.Set.of("a1", "b1", "c1"), java.util.Set.of("a1", "b1", "c1", "x"))).isEqualTo(1.0);
    }
}
