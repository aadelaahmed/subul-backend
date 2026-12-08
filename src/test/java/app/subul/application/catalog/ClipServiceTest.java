package app.subul.application.catalog;

import static app.subul.TestFixtures.assertDomainError;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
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

import app.subul.application.catalog.ClipService.ClipFields;
import app.subul.domain.DomainException.Reason;
import app.subul.domain.catalog.ClipLengths;
import app.subul.domain.catalog.ClipView;
import app.subul.domain.catalog.LengthBands;
import app.subul.domain.catalog.RankedClip;
import app.subul.domain.catalog.Video;

class ClipServiceTest {

    final ClipRepository clips = mock(ClipRepository.class);
    final BabRepository babs = mock(BabRepository.class);
    final VideoService videos = mock(VideoService.class);
    final List<Long> wantedPictures = new java.util.ArrayList<>();
    final ClipService service = new ClipService(clips, babs, videos, new ClipLengths(new LengthBands(8, 45)),
            wantedPictures::add);

    /** A 10-minute video. */
    static final Video VIDEO = new Video(3, "youtube", "dQw4w9WgXcQ", "u", "T", null, 600, null, null, null);
    static final Video NO_DURATION = new Video(4, "other", "x", "u", null, null, null, null, null, null);

    static RankedClip ranked(long id) {
        return ranked(id, "long", false);
    }

    static RankedClip ranked(long id, String length, boolean manual) {
        return new RankedClip(new ClipView(id, "Title", null, 0, null, "u", true, length,
                new ClipView.VideoInfo(3, "youtube", "T", null, 600, null), null, List.of()), 1, true, manual, 3L, null);
    }

    /** Length left to the server. */
    static ClipFields fields(int start, Integer end, String title, List<Long> babIds) {
        return new ClipFields(start, end, title, null, null, true, babIds);
    }

    @BeforeEach
    void knownBabs() {
        when(babs.countExisting(anyCollection())).thenAnswer(inv -> {
            var ids = (java.util.Collection<?>) inv.getArgument(0);
            return (int) ids.stream().filter(id -> Set.of(1L, 2L).contains(id)).count();
        });
        // The whole 10-minute video: medium.
        when(clips.insert(any(), any(), eq(0), eq(null), eq("Title"), eq(null), eq("medium"), eq(false), eq(true), eq(9L))).thenReturn(5L);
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
        assertDomainError(() -> service.create(VIDEO, fields(-1, null, "Title", List.of(1L)), 9L), Reason.INVALID);
        assertDomainError(() -> service.create(VIDEO, fields(100, 100, "Title", List.of(1L)), 9L), Reason.INVALID);
        assertDomainError(() -> service.create(VIDEO, fields(100, 50, "Title", List.of(1L)), 9L), Reason.INVALID);
    }

    @Test
    void rejectsClipsPastTheEndOfTheVideo() {
        assertDomainError(() -> service.create(VIDEO, fields(600, null, "Title", List.of(1L)), 9L), Reason.INVALID);
        assertDomainError(() -> service.create(VIDEO, fields(0, 601, "Title", List.of(1L)), 9L), Reason.INVALID);
    }

    @Test
    void anyLengthIsFineWhenTheDurationIsUnknown() {
        // 4000 seconds from the end time: long, computed.
        when(clips.insert(any(), any(), eq(5000), eq(9000), eq("Title"), eq(null), eq("long"), eq(false), eq(true), eq(9L))).thenReturn(5L);
        service.create(NO_DURATION, fields(5000, 9000, "Title", List.of(1L)), 9L);
        verify(clips).appendToBab(5, 1);
    }

    @Test
    void endingExactlyAtTheEndIsFine() {
        when(clips.insert(any(), any(), eq(0), eq(600), eq("Title"), eq(null), eq("medium"), eq(false), eq(true), eq(9L))).thenReturn(5L);
        service.create(VIDEO, fields(0, 600, "Title", List.of(1L)), 9L);
        verify(clips).appendToBab(5, 1);
    }

    @Test
    void requiresATitleAndAtLeastOneKnownBab() {
        assertDomainError(() -> service.create(VIDEO, fields(0, null, "  ", List.of(1L)), 9L), Reason.INVALID);
        assertDomainError(() -> service.create(VIDEO, fields(0, null, "Title", List.of()), 9L), Reason.INVALID);
        assertDomainError(() -> service.create(VIDEO, fields(0, null, "Title", null), 9L), Reason.INVALID);
        assertDomainError(() -> service.create(VIDEO, fields(0, null, "Title", List.of(1L, 77L)), 9L), Reason.INVALID);
        verify(clips, never()).appendToBab(anyLong(), anyLong());
    }

    @Test
    void thePictureSwitch_isStoredOnlyWhenTurnedOffOrChanged() {
        service.create(VIDEO, fields(0, null, "Title", List.of(1L)), 9L);
        verify(clips, never()).setUseVideoPicture(anyLong(), org.mockito.ArgumentMatchers.anyBoolean());  // on by default

        service.create(VIDEO, new ClipFields(0, null, "Title", null, null, true, List.of(1L), false), 9L);
        verify(clips).setUseVideoPicture(5, false);

        when(videos.get(3)).thenReturn(VIDEO);
        service.update(5, new ClipFields(0, null, "Title", null, null, true, List.of(1L)));  // not sent: kept
        service.update(5, new ClipFields(0, null, "Title", null, null, true, List.of(1L), true));  // already on
        verify(clips, never()).setUseVideoPicture(5, true);
        service.update(5, new ClipFields(0, null, "Title", null, null, true, List.of(1L), false));
        verify(clips, org.mockito.Mockito.times(2)).setUseVideoPicture(5, false);
    }

    @Test
    void updateKeepsOrderInAbwabItStaysInAndDropsTheRest() {
        when(clips.findById(5)).thenReturn(Optional.of(ranked(5)));
        when(videos.get(3)).thenReturn(VIDEO);

        service.update(5, new ClipFields(10, 20, "New", "s", null, false, List.of(2L)));

        verify(clips).update(5, 3L, null, 10, 20, "New", "s", "short", false, false);  // 10 seconds now: short
        verify(clips).unlinkFromOtherBabs(eq(5L), eq(Set.of(2L)));
        verify(clips).appendToBab(5, 2);
    }

    @Test
    void updatingOrDeletingAMissingClipIsNotFound() {
        when(clips.findById(404)).thenReturn(Optional.empty());
        when(clips.delete(404)).thenReturn(0);
        assertDomainError(() -> service.update(404, fields(0, null, "T", List.of(1L))), Reason.NOT_FOUND);
        assertDomainError(() -> service.delete(404), Reason.NOT_FOUND);
        assertDomainError(() -> service.get(404), Reason.NOT_FOUND);
    }

    @Test
    void theShowHideSwitchChangesOnlyPublishedAndRefusesAnUnknownClip() {
        when(clips.setPublished(5, false)).thenReturn(1);

        ClipService.AdminClip hidden = service.setPublished(5, false);

        verify(clips).setPublished(5, false);
        verify(clips, never()).update(anyLong(), any(), any(), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyBoolean(), org.mockito.ArgumentMatchers.anyBoolean());
        verify(clips, never()).unlinkFromOtherBabs(anyLong(), anyCollection());
        assertThat(hidden.clip().id()).isEqualTo(5);
        assertDomainError(() -> service.setPublished(404, true), Reason.NOT_FOUND);
    }

    @Test
    void aNewClipsLengthIsComputed_orTheAdminsPick() {
        // 2 minutes: short, computed.
        when(clips.insert(any(), any(), eq(0), eq(120), eq("Title"), eq(null), eq("short"), eq(false), eq(true), eq(9L))).thenReturn(5L);
        service.create(VIDEO, fields(0, 120, "Title", List.of(1L)), 9L);
        verify(clips).appendToBab(5, 1);
        // The admin picked medium for 20 minutes: what the times give, so not marked as theirs.
        when(clips.insert(any(), any(), eq(0), eq(1200), eq("Title"), eq(null), eq("medium"), eq(false), eq(true), eq(9L))).thenReturn(6L);
        when(clips.findById(6)).thenReturn(Optional.of(ranked(6)));
        service.create(NO_DURATION, new ClipFields(0, 1200, "Title", null, "medium", true, List.of(1L)), 9L);
        verify(clips).appendToBab(6, 1);
        // Long for 2 minutes: the admin's own call, kept and marked.
        when(clips.insert(any(), any(), eq(0), eq(120), eq("Title"), eq(null), eq("long"), eq(true), eq(true), eq(9L))).thenReturn(7L);
        when(clips.findById(7)).thenReturn(Optional.of(ranked(7)));
        service.create(VIDEO, new ClipFields(0, 120, "Title", null, "long", true, List.of(1L)), 9L);
        verify(clips).appendToBab(7, 1);
    }

    @Test
    void aShortsLinkIsShortWhateverTheTimes() {
        when(clips.insert(any(), any(), eq(0), eq(null), eq("Title"), eq(null), eq("short"), eq(false), eq(true), eq(9L))).thenReturn(8L);
        when(clips.findById(8)).thenReturn(Optional.of(ranked(8)));
        service.create(ClipService.Links.videoOnly(VIDEO), fields(0, null, "Title", List.of(1L)), 9L, "https://www.youtube.com/shorts/dQw4w9WgXcQ");
        verify(clips).appendToBab(8, 1);
    }

    @Test
    void anUnknownLengthMustBePicked_andABadValueIsRefused() {
        assertDomainError(() -> service.create(NO_DURATION, fields(0, null, "Title", List.of(1L)), 9L), Reason.INVALID);
        assertDomainError(() -> service.create(VIDEO, new ClipFields(0, 120, "Title", null, "tiny", true, List.of(1L)), 9L),
                Reason.INVALID);
        verify(clips, never()).insert(any(), any(), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyBoolean(), org.mockito.ArgumentMatchers.anyBoolean(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void updateCanChangeTheLength_andTheAdminsPickSticks() {
        when(videos.get(3)).thenReturn(VIDEO);
        service.update(5, new ClipFields(0, 600, "T", null, "short", true, List.of(1L)));
        verify(clips).update(5, 3L, null, 0, 600, "T", null, "short", true, true);

        // Picked by hand earlier: new times keep it.
        when(clips.findById(5)).thenReturn(Optional.of(ranked(5, "short", true)));
        service.update(5, new ClipFields(60, 600, "T", null, "short", true, List.of(1L)));
        verify(clips).update(5, 3L, null, 60, 600, "T", null, "short", true, true);
    }

    @Test
    void sendingTheCurrentLengthBackStillFollowsTheTimes() {
        when(videos.get(3)).thenReturn(VIDEO);
        when(clips.findById(5)).thenReturn(Optional.of(ranked(5, "medium", false)));
        service.update(5, new ClipFields(0, 60, "T", null, "medium", true, List.of(1L)));
        verify(clips).update(5, 3L, null, 0, 60, "T", null, "short", false, true);
    }

    @Test
    void theLengthSwitchChangesOnlyTheLength() {
        when(clips.setLength(5, "medium")).thenReturn(1);

        assertThat(service.setLength(5, "medium").clip().id()).isEqualTo(5);
        verify(clips).setLength(5, "medium");
        assertDomainError(() -> service.setLength(5, "tiny"), Reason.INVALID);
        assertDomainError(() -> service.setLength(5, null), Reason.INVALID);
        assertDomainError(() -> service.setLength(404, "long"), Reason.NOT_FOUND);
    }

    // ---------- video and audio links ----------

    /** A 9-minute SoundCloud episode (as if its length were known) and one with no length. */
    static final Video SOUND = new Video(6, "other", "https://soundcloud.com/a/b", "https://soundcloud.com/a/b", null, null,
            540, null, null, null);
    static final Video SOUND_NO_LENGTH = new Video(7, "other", "https://soundcloud.com/a/c", "https://soundcloud.com/a/c",
            null, null, null, null, null, null);

    @Test
    void anAudioOnlyClipIsStoredWithNoVideo() {
        when(clips.insert(eq(null), eq(6L), eq(0), eq(null), eq("Title"), eq(null), eq("medium"), eq(false), eq(true), eq(9L)))
                .thenReturn(5L);
        service.create(new ClipService.Links(null, SOUND), fields(0, null, "Title", List.of(1L)), 9L);
        verify(clips).appendToBab(5, 1);
    }

    @Test
    void bothLinks_theLengthComesFromWhicheverIsKnown_andTheTimesMustFitBoth() {
        // The video's length is unknown (a Facebook video, say): the audio link's 9 minutes give medium.
        when(clips.insert(eq(4L), eq(6L), eq(0), eq(null), eq("Title"), eq(null), eq("medium"), eq(false), eq(true), eq(9L)))
                .thenReturn(5L);
        service.create(new ClipService.Links(NO_DURATION, SOUND), fields(0, null, "Title", List.of(1L)), 9L);
        verify(clips).appendToBab(5, 1);
        // One time span for both: it may not run past the end of the shorter one.
        assertDomainError(() -> service.create(new ClipService.Links(VIDEO, SOUND), fields(0, 570, "Title", List.of(1L)), 9L),
                Reason.INVALID);
    }

    @Test
    void aClipWithNoLinkIsRefused() {
        var e = assertDomainError(() -> service.create(new ClipService.Links(null, null), fields(0, 60, "Title", List.of(1L)), 9L),
                Reason.INVALID);
        assertThat(e.fieldErrors()).containsKey("url");
    }

    @Test
    void anAudioLinkWithNoLengthNeedsAnEndTimeOrAPick() {
        assertDomainError(() -> service.create(new ClipService.Links(null, SOUND_NO_LENGTH), fields(0, null, "Title", List.of(1L)), 9L),
                Reason.INVALID);
    }

    @Test
    void attachingASuggestionAddsOnlyTheLinkTheClipLacks() {
        when(clips.findById(5)).thenReturn(Optional.of(ranked(5)));  // video 3, no audio
        when(videos.get(3)).thenReturn(VIDEO);

        service.addMissingLinks(5, new ClipService.Links(NO_DURATION, SOUND));

        verify(clips).setLinks(5, 3L, 6L);  // its own video link stays; the audio link is added
    }

    @Test
    void nothingToAddChangesNothing() {
        when(clips.findById(5)).thenReturn(Optional.of(ranked(5)));
        when(videos.get(3)).thenReturn(VIDEO);

        service.addMissingLinks(5, new ClipService.Links(NO_DURATION, null));

        verify(clips, never()).setLinks(anyLong(), any(), any());
    }

    // ---------- Link pictures (doc 38) ----------

    static final Video TIKTOK = new Video(8, "other", "https://www.tiktok.com/@u/video/7", "https://www.tiktok.com/@u/video/7",
            null, null, null, null, null, null);

    @Test
    void savingAClipWithATikTokLinkWithoutAPicture_asksForIt_aYouTubeLinkDoesNot() {
        when(clips.insert(any(), any(), eq(0), eq(60), eq("Title"), eq(null), eq("short"), eq(false), eq(true), eq(9L))).thenReturn(5L);

        service.create(ClipService.Links.videoOnly(TIKTOK), new ClipFields(0, 60, "Title", null, "short", true, List.of(1L)), 9L);
        assertThat(wantedPictures).containsExactly(8L);

        wantedPictures.clear();
        when(clips.insert(any(), any(), eq(0), eq(60), eq("Title"), eq(null), eq("short"), eq(true), eq(true), eq(9L))).thenReturn(5L);
        service.create(ClipService.Links.videoOnly(VIDEO), new ClipFields(0, 60, "Title", null, "short", true, List.of(1L)), 9L);
        assertThat(wantedPictures).isEmpty();
    }

    @Test
    void aTikTokLinkThatHasItsPictureAlready_asksForNothing() {
        Video kept = new Video(8, "other", "https://www.tiktok.com/@u/video/7", "https://www.tiktok.com/@u/video/7",
                null, null, null, "/api/v1/videos/8/picture?v=1", null, null);
        when(clips.insert(any(), any(), eq(0), eq(60), eq("Title"), eq(null), eq("short"), eq(false), eq(true), eq(9L))).thenReturn(5L);

        service.create(ClipService.Links.videoOnly(kept), new ClipFields(0, 60, "Title", null, "short", true, List.of(1L)), 9L);
        assertThat(wantedPictures).isEmpty();
    }
}
