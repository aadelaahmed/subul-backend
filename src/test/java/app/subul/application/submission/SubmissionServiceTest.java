package app.subul.application.submission;

import static app.subul.TestFixtures.assertDomainError;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import app.subul.TestFixtures;
import app.subul.application.account.UserRepository;
import app.subul.application.catalog.BabRepository;
import app.subul.application.catalog.ClipService;
import app.subul.application.catalog.VideoService;
import app.subul.domain.DomainException.Reason;
import app.subul.domain.account.User;
import app.subul.domain.catalog.Bab;
import app.subul.domain.catalog.ClipLengths;
import app.subul.domain.catalog.ClipView;
import app.subul.domain.catalog.LengthBands;
import app.subul.domain.catalog.Video;
import app.subul.domain.submission.ExistingClip;
import app.subul.domain.submission.Submission;

class SubmissionServiceTest {

    static final Instant NOW_INSTANT = Instant.parse("2026-12-02T10:00:00Z");
    static final OffsetDateTime NOW = NOW_INSTANT.atOffset(ZoneOffset.UTC);
    static final String ID = "dQw4w9WgXcQ";
    static final String KEY = "youtube:" + ID;
    static final long USER = 9, ADMIN = 1;
    static final String REASON = "بيشرح التوبة بطريقة قريبة للشباب";

    final SubmissionRepository submissions = mock(SubmissionRepository.class);
    final UserRepository users = mock(UserRepository.class);
    final BabRepository babs = mock(BabRepository.class);
    final ClipService clips = mock(ClipService.class);
    final VideoService videos = mock(VideoService.class);
    final SubmissionService service = new SubmissionService(submissions, users, babs, clips, videos,
            new ClipLengths(new LengthBands(8, 45)), TestFixtures.submissionSettings(3), Clock.fixed(NOW_INSTANT, ZoneOffset.UTC));

    static Submission row(long id, String key, String status, OffsetDateTime expiresAt, OffsetDateTime createdAt) {
        return new Submission(id, USER, "Ali", "https://youtu.be/" + ID + "?t=90", key, 1, "التوبة",
                90, null, "long", REASON, status, createdAt, expiresAt, null, null, null, null);
    }

    static Submission pending(long id) {
        return row(id, KEY, "pending", NOW.plusDays(3), NOW.minusDays(4));
    }

    static Video video(String externalId) {
        return new Video(3, "youtube", externalId, "u", "T", null, 3600, null, null, NOW);
    }

    static ClipService.AdminClip clip(long id, long videoId) {
        return new ClipService.AdminClip(new ClipView(id, "T", null, 0, null, "u", true, "long",
                new ClipView.VideoInfo(videoId, "youtube", "T", null, 3600, null), null), true, List.of(1L));
    }

    @BeforeEach
    void defaults() {
        when(users.findById(USER)).thenReturn(Optional.of(new User(USER, "dev", "Ali", null, "user")));
        when(babs.findById(1)).thenReturn(Optional.of(new Bab(1, "tawba", "التوبة", null, 1, true, 0, 0, 0)));
        when(babs.findById(2)).thenReturn(Optional.of(new Bab(2, "hidden", "H", null, 2, false, 0, 0, 0)));
        when(babs.findById(3)).thenReturn(Optional.empty());
        when(submissions.countByUserSince(eq(USER), any())).thenReturn(0);
        when(submissions.insert(anyLong(), anyString(), anyString(), anyLong(), any(), any(), any(), any(), any()))
                .thenReturn(100L);
        when(submissions.findById(100)).thenReturn(Optional.of(pending(100)));
    }

    // ---------- submit ----------

    @Test
    void takesTheStartTimeFromTheLinkAndExpiresInSevenDays() {
        service.submit(USER, new SubmissionService.NewSubmission(
                "  https://www.youtube.com/watch?v=" + ID + "&t=90  ", 1, null, null, "  " + REASON + "  "));

        // No end time: the length waits for the admin.
        verify(submissions).insert(USER, "https://www.youtube.com/watch?v=" + ID + "&t=90", KEY, 1L, 90, null,
                null, REASON, NOW.plusDays(7));
    }

    @Test
    void anExplicitStartWinsOverTheLink() {
        service.submit(USER, new SubmissionService.NewSubmission("https://youtu.be/" + ID + "?t=90", 1, 30, 120, REASON));
        verify(submissions).insert(eq(USER), anyString(), eq(KEY), eq(1L), eq(30), eq(120), eq("short"), eq(REASON), any());
    }

    @Test
    void theLengthIsComputed_aShortsLinkIsShort() {
        service.submit(USER, new SubmissionService.NewSubmission(
                "https://www.youtube.com/shorts/" + ID, 1, null, null, REASON));
        verify(submissions).insert(eq(USER), eq("https://www.youtube.com/shorts/" + ID), eq(KEY), eq(1L), isNull(),
                isNull(), eq("short"), eq(REASON), any());
    }

    @Test
    void suggestingNeverCallsYouTube_theLengthComesFromWhatTheUserTyped() {
        service.submit(USER, new SubmissionService.NewSubmission("https://youtu.be/" + ID, 1, 60, 60 + 20 * 60, REASON));
        verify(submissions).insert(eq(USER), anyString(), eq(KEY), eq(1L), eq(60), eq(1260), eq("medium"), eq(REASON), any());
        service.submit(USER, new SubmissionService.NewSubmission("https://www.facebook.com/watch/?v=1", 1, null, null, REASON));
        verify(submissions).insert(eq(USER), anyString(), anyString(), eq(1L), isNull(), isNull(), isNull(), eq(REASON), any());
        verify(videos, never()).resolve(anyString(), any());
    }

    @Test
    void theReasonIsOptional_blankIsStoredAsNone() {
        service.submit(USER, new SubmissionService.NewSubmission("https://youtu.be/" + ID, 1, null, null, "   "));
        service.submit(USER, new SubmissionService.NewSubmission("https://youtu.be/" + ID, 1, null, null, null));
        verify(submissions, org.mockito.Mockito.times(2))
                .insert(eq(USER), anyString(), eq(KEY), eq(1L), any(), any(), any(), isNull(), any());
        service.submit(USER, new SubmissionService.NewSubmission("https://youtu.be/" + ID, 1, null, null, " ok "));
        verify(submissions).insert(eq(USER), anyString(), eq(KEY), eq(1L), any(), any(), any(), eq("ok"), any());
    }

    @Test
    void rejectsBadLinksAndUnknownOrHiddenAbwab() {
        assertDomainError(() -> service.submit(USER, new SubmissionService.NewSubmission("not a link", 1, null, null, REASON)),
                Reason.INVALID);
        assertDomainError(() -> service.submit(USER, new SubmissionService.NewSubmission("https://youtu.be/" + ID, 2, null, null, REASON)),
                Reason.INVALID);
        assertDomainError(() -> service.submit(USER, new SubmissionService.NewSubmission("https://youtu.be/" + ID, 3, null, null, REASON)),
                Reason.INVALID);
    }

    @Test
    void rejectsAnEndBeforeTheStart() {
        assertDomainError(() -> service.submit(USER, new SubmissionService.NewSubmission(
                "https://youtu.be/" + ID, 1, 100, 100, REASON)), Reason.INVALID);
        // The start can come from the link too.
        assertDomainError(() -> service.submit(USER, new SubmissionService.NewSubmission(
                "https://youtu.be/" + ID + "?t=300", 1, null, 200, REASON)), Reason.INVALID);
    }

    @Test
    void enforcesTheDailyLimit() {
        when(submissions.countByUserSince(USER, NOW.minusDays(1))).thenReturn(3);
        assertDomainError(() -> service.submit(USER, new SubmissionService.NewSubmission(
                "https://youtu.be/" + ID, 1, null, null, REASON)), Reason.LIMIT_REACHED);
    }

    @Test
    void aDeletedAccountMustSignInAgain() {
        when(users.findById(USER)).thenReturn(Optional.empty());
        assertDomainError(() -> service.submit(USER, new SubmissionService.NewSubmission(
                "https://youtu.be/" + ID, 1, null, null, REASON)), Reason.UNAUTHENTICATED);
    }

    // ---------- accept / reject ----------

    @Test
    void acceptCreatesAClipWithTheUsersTimesAndBab() {
        when(submissions.findByIdForUpdate(50)).thenReturn(Optional.of(pending(50)));
        when(submissions.findById(50)).thenReturn(Optional.of(pending(50)));
        when(videos.resolve(anyString(), isNull())).thenReturn(video(ID));
        when(clips.create(any(), any(), eq(ADMIN), any())).thenReturn(clip(42, 3));

        service.accept(50, ADMIN, new SubmissionService.Acceptance(null, "عنوان", null, null, null, null, null, null, " شكرا "));

        ArgumentCaptor<ClipService.ClipFields> fields = ArgumentCaptor.forClass(ClipService.ClipFields.class);
        verify(clips).create(eq(video(ID)), fields.capture(), eq(ADMIN), eq("https://youtu.be/" + ID + "?t=90"));
        // No length from the admin: computed from the final times when the clip is made.
        assertThat(fields.getValue()).isEqualTo(new ClipService.ClipFields(90, null, "عنوان", null, null, true, List.of(1L)));
        verify(submissions).markAccepted(50, 42, ADMIN, "شكرا", NOW);
    }

    @Test
    void theAdminCanChangeTheLengthWhenAccepting() {
        when(submissions.findByIdForUpdate(50)).thenReturn(Optional.of(pending(50)));
        when(submissions.findById(50)).thenReturn(Optional.of(pending(50)));
        when(videos.resolve(anyString(), isNull())).thenReturn(video(ID));
        when(clips.create(any(), any(), eq(ADMIN), any())).thenReturn(clip(42, 3));

        service.accept(50, ADMIN, new SubmissionService.Acceptance(null, "عنوان", null, null, null, "medium", null, null, null));

        ArgumentCaptor<ClipService.ClipFields> fields = ArgumentCaptor.forClass(ClipService.ClipFields.class);
        verify(clips).create(any(), fields.capture(), eq(ADMIN), any());
        assertThat(fields.getValue().length()).isEqualTo("medium");
    }

    @Test
    void acceptOntoAnExistingClipOfTheSameVideo() {
        when(submissions.findByIdForUpdate(50)).thenReturn(Optional.of(pending(50)));
        when(submissions.findById(50)).thenReturn(Optional.of(pending(50)));
        when(clips.get(42)).thenReturn(clip(42, 3));
        when(videos.get(3)).thenReturn(video(ID));

        service.accept(50, ADMIN, new SubmissionService.Acceptance(42L, null, null, null, null, null, List.of(1L, 2L), null, null));

        verify(clips).addToBabs(42, List.of(1L, 2L));
        verify(clips, never()).create(any(), any(), any(), any());
        verify(submissions).markAccepted(50, 42, ADMIN, null, NOW);
    }

    @Test
    void refusesAnExistingClipFromAnotherVideo() {
        when(submissions.findByIdForUpdate(50)).thenReturn(Optional.of(pending(50)));
        when(clips.get(42)).thenReturn(clip(42, 3));
        when(videos.get(3)).thenReturn(video("AAAAAAAAAAA"));

        assertDomainError(() -> service.accept(50, ADMIN,
                new SubmissionService.Acceptance(42L, null, null, null, null, null, null, null, null)), Reason.INVALID);
        verify(submissions, never()).markAccepted(anyLong(), anyLong(), anyLong(), any(), any());
    }

    @Test
    void aNewClipNeedsATitle() {
        when(submissions.findByIdForUpdate(50)).thenReturn(Optional.of(pending(50)));
        assertDomainError(() -> service.accept(50, ADMIN,
                new SubmissionService.Acceptance(null, " ", null, null, null, null, null, null, null)), Reason.INVALID);
    }

    @Test
    void onlyPendingUnexpiredSuggestionsCanBeReviewed() {
        when(submissions.findByIdForUpdate(404)).thenReturn(Optional.empty());
        when(submissions.findByIdForUpdate(51)).thenReturn(Optional.of(row(51, KEY, "accepted", NOW.plusDays(1), NOW)));
        when(submissions.findByIdForUpdate(52)).thenReturn(Optional.of(row(52, KEY, "pending", NOW.minusMinutes(1), NOW.minusDays(8))));
        var accept = new SubmissionService.Acceptance(null, "T", null, null, null, null, null, null, null);

        assertDomainError(() -> service.accept(404, ADMIN, accept), Reason.NOT_FOUND);
        assertDomainError(() -> service.accept(51, ADMIN, accept), Reason.CONFLICT);
        assertDomainError(() -> service.accept(52, ADMIN, accept), Reason.CONFLICT);
        assertDomainError(() -> service.reject(51, ADMIN, null), Reason.CONFLICT);
        assertDomainError(() -> service.reject(52, ADMIN, null), Reason.CONFLICT);
    }

    @Test
    void rejectKeepsTheNote() {
        when(submissions.findByIdForUpdate(50)).thenReturn(Optional.of(pending(50)));
        when(submissions.findById(50)).thenReturn(Optional.of(pending(50)));
        service.reject(50, ADMIN, "  مكرر  ");
        verify(submissions).markRejected(50, ADMIN, "مكرر", NOW);
    }

    // ---------- review queue ----------

    @Test
    void groupsByVideoAndPutsTheSoonestToExpireFirst() {
        String other = "youtube:AAAAAAAAAAA";
        when(submissions.findByStatus("pending", NOW, 500)).thenReturn(List.of(
                row(1, other, "pending", NOW.plusDays(2), NOW.minusDays(5)),
                row(2, KEY, "pending", NOW.plusDays(6), NOW.minusDays(1)),
                row(3, KEY, "pending", NOW.plusDays(5), NOW.minusDays(2))));
        when(submissions.existingClipsFor(any())).thenReturn(List.of(new ExistingClip(KEY, 42, "Clip")));

        List<SubmissionService.ReviewGroup> groups = service.reviewQueue("pending");

        assertThat(groups).extracting(SubmissionService.ReviewGroup::videoKey).containsExactly(other, KEY);
        assertThat(groups.get(1).count()).isEqualTo(2);
        assertThat(groups.get(1).earliestExpiresAt()).isEqualTo(NOW.plusDays(5));
        assertThat(groups.get(1).existingClips()).extracting(ExistingClip::clipId).containsExactly(42L);
        assertThat(groups.get(0).existingClips()).isEmpty();
    }

    @Test
    void historyIsMostRecentFirst() {
        String other = "youtube:AAAAAAAAAAA";
        when(submissions.findByStatus("rejected", NOW, 500)).thenReturn(List.of(
                row(1, other, "rejected", NOW, NOW.minusDays(5)),
                row(2, KEY, "rejected", NOW, NOW.minusDays(1))));

        assertThat(service.reviewQueue("rejected")).extracting(SubmissionService.ReviewGroup::videoKey)
                .containsExactly(KEY, other);
    }

    @Test
    void unknownStatusIsABadRequest() {
        assertDomainError(() -> service.reviewQueue("done"), Reason.INVALID);
    }

    @Test
    void expiryUsesTheCurrentTime() {
        when(submissions.expireDue(NOW)).thenReturn(4);
        assertThat(service.expireDue()).isEqualTo(4);
    }
}
