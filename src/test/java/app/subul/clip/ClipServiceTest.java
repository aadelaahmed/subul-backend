package app.subul.clip;

import static app.subul.TestFixtures.assertApiError;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import app.subul.bab.BabRepository;
import app.subul.clip.ClipService.ClipFields;
import app.subul.video.VideoRepository.VideoRow;
import app.subul.video.VideoService;

class ClipServiceTest {

    final ClipRepository clips = mock(ClipRepository.class);
    final BabRepository babs = mock(BabRepository.class);
    final VideoService videos = mock(VideoService.class);
    final ClipService service = new ClipService(clips, babs, videos);

    /** A 10-minute video. */
    static final VideoRow VIDEO = new VideoRow(3, "youtube", "dQw4w9WgXcQ", "u", "T", null, 600, null, null, null);
    static final VideoRow NO_DURATION = new VideoRow(4, "other", "x", "u", null, null, null, null, null, null);

    static ClipRepository.Ranked ranked(long id) {
        return new ClipRepository.Ranked(new ClipView(id, "Title", null, 0, null, "u", true, "long",
                new ClipView.VideoInfo(3, "youtube", "T", null, 600, null), null), 1, true);
    }

    static ClipFields fields(int start, Integer end, String title, List<Long> babIds) {
        return new ClipFields(start, end, title, null, null, true, babIds);
    }

    @BeforeEach
    void knownBabs() {
        when(babs.countExisting(anyCollection())).thenAnswer(inv -> {
            var ids = (java.util.Collection<?>) inv.getArgument(0);
            return (int) ids.stream().filter(id -> Set.of(1L, 2L).contains(id)).count();
        });
        when(clips.insert(anyLong(), eq(0), eq(null), eq("Title"), eq(null), eq("long"), eq(true), eq(9L))).thenReturn(5L);
        when(clips.findById(5)).thenReturn(Optional.of(ranked(5)));
        when(clips.babIdsOf(5)).thenReturn(List.of(1L, 2L));
    }

    @Test
    void createsAClipAndAddsItToEachBabOnce() {
        ClipService.AdminClip created = service.create(VIDEO, fields(0, null, "  Title ", List.of(1L, 2L, 1L)), 9L);

        assertThat(created.clip().id()).isEqualTo(5);
        assertThat(created.babIds()).containsExactly(1L, 2L);
        verify(clips, times(1)).appendToBab(5, 1);
        verify(clips, times(1)).appendToBab(5, 2);
    }

    @Test
    void rejectsBadTimes() {
        assertApiError(() -> service.create(VIDEO, fields(-1, null, "Title", List.of(1L)), 9L), HttpStatus.BAD_REQUEST);
        assertApiError(() -> service.create(VIDEO, fields(100, 100, "Title", List.of(1L)), 9L), HttpStatus.BAD_REQUEST);
        assertApiError(() -> service.create(VIDEO, fields(100, 50, "Title", List.of(1L)), 9L), HttpStatus.BAD_REQUEST);
    }

    @Test
    void rejectsClipsPastTheEndOfTheVideo() {
        assertApiError(() -> service.create(VIDEO, fields(600, null, "Title", List.of(1L)), 9L), HttpStatus.BAD_REQUEST);
        assertApiError(() -> service.create(VIDEO, fields(0, 601, "Title", List.of(1L)), 9L), HttpStatus.BAD_REQUEST);
    }

    @Test
    void anyLengthIsFineWhenTheDurationIsUnknown() {
        when(clips.insert(anyLong(), eq(5000), eq(9000), eq("Title"), eq(null), eq("long"), eq(true), eq(9L))).thenReturn(5L);
        service.create(NO_DURATION, fields(5000, 9000, "Title", List.of(1L)), 9L);
        verify(clips).appendToBab(5, 1);
    }

    @Test
    void endingExactlyAtTheEndIsFine() {
        when(clips.insert(anyLong(), eq(0), eq(600), eq("Title"), eq(null), eq("long"), eq(true), eq(9L))).thenReturn(5L);
        service.create(VIDEO, fields(0, 600, "Title", List.of(1L)), 9L);
        verify(clips).appendToBab(5, 1);
    }

    @Test
    void requiresATitleAndAtLeastOneKnownBab() {
        assertApiError(() -> service.create(VIDEO, fields(0, null, "  ", List.of(1L)), 9L), HttpStatus.BAD_REQUEST);
        assertApiError(() -> service.create(VIDEO, fields(0, null, "Title", List.of()), 9L), HttpStatus.BAD_REQUEST);
        assertApiError(() -> service.create(VIDEO, fields(0, null, "Title", null), 9L), HttpStatus.BAD_REQUEST);
        assertApiError(() -> service.create(VIDEO, fields(0, null, "Title", List.of(1L, 77L)), 9L), HttpStatus.BAD_REQUEST);
        verify(clips, never()).appendToBab(anyLong(), anyLong());
    }

    @Test
    void updateKeepsOrderInAbwabItStaysInAndDropsTheRest() {
        when(clips.findById(5)).thenReturn(Optional.of(ranked(5)));
        when(videos.get(3)).thenReturn(VIDEO);

        service.update(5, new ClipFields(10, 20, "New", "s", null, false, List.of(2L)));

        verify(clips).update(5, 10, 20, "New", "s", "long", false);
        verify(clips).unlinkFromOtherBabs(eq(5L), eq(Set.of(2L)));
        verify(clips).appendToBab(5, 2);
    }

    @Test
    void updatingOrDeletingAMissingClipIsNotFound() {
        when(clips.findById(404)).thenReturn(Optional.empty());
        when(clips.delete(404)).thenReturn(0);
        assertApiError(() -> service.update(404, fields(0, null, "T", List.of(1L))), HttpStatus.NOT_FOUND);
        assertApiError(() -> service.delete(404), HttpStatus.NOT_FOUND);
        assertApiError(() -> service.get(404), HttpStatus.NOT_FOUND);
    }

    @Test
    void theShowHideSwitchChangesOnlyPublishedAndRefusesAnUnknownClip() {
        when(clips.setPublished(5, false)).thenReturn(1);

        ClipService.AdminClip hidden = service.setPublished(5, false);

        verify(clips).setPublished(5, false);
        verify(clips, never()).update(anyLong(), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyBoolean());
        verify(clips, never()).unlinkFromOtherBabs(anyLong(), anyCollection());
        assertThat(hidden.clip().id()).isEqualTo(5);
        assertApiError(() -> service.setPublished(404, true), HttpStatus.NOT_FOUND);
    }

    @Test
    void anUnchosenLengthIsGuessedFromTheTimes() {
        when(clips.insert(anyLong(), eq(0), eq(120), eq("Title"), eq(null), eq("short"), eq(true), eq(9L))).thenReturn(5L);
        service.create(VIDEO, fields(0, 120, "Title", List.of(1L)), 9L);
        verify(clips).appendToBab(5, 1);
    }

    @Test
    void aChosenLengthIsKeptAndABadOneRefused() {
        when(clips.insert(anyLong(), eq(0), eq(120), eq("Title"), eq(null), eq("long"), eq(true), eq(9L))).thenReturn(5L);
        service.create(VIDEO, new ClipFields(0, 120, "Title", null, "long", true, List.of(1L)), 9L);
        verify(clips).appendToBab(5, 1);

        assertApiError(() -> service.create(VIDEO, new ClipFields(0, 120, "Title", null, "medium", true, List.of(1L)), 9L),
                HttpStatus.BAD_REQUEST);
    }

    @Test
    void updateCanChangeTheLength() {
        when(videos.get(3)).thenReturn(VIDEO);
        service.update(5, new ClipFields(0, 600, "T", null, "short", true, List.of(1L)));
        verify(clips).update(5, 0, 600, "T", null, "short", true);
    }

    @Test
    void theShortLongSwitchChangesOnlyTheLength() {
        when(clips.setLength(5, "short")).thenReturn(1);

        assertThat(service.setLength(5, "short").clip().id()).isEqualTo(5);
        verify(clips).setLength(5, "short");
        assertApiError(() -> service.setLength(5, "medium"), HttpStatus.BAD_REQUEST);
        assertApiError(() -> service.setLength(5, null), HttpStatus.BAD_REQUEST);
        assertApiError(() -> service.setLength(404, "long"), HttpStatus.NOT_FOUND);
    }
}
