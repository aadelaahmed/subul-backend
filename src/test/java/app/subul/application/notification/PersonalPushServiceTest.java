package app.subul.application.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import app.subul.application.broadcast.PushSender;
import app.subul.application.catalog.ClipRepository;
import app.subul.application.submission.SubmissionRepository;
import app.subul.domain.DomainException;
import app.subul.domain.catalog.ClipView;
import app.subul.domain.catalog.RankedClip;
import app.subul.domain.submission.Submission;

/** NEXT-TASKS N19: who hears what, gone tokens forgotten, nothing without Firebase or a phone; registering a phone. */
class PersonalPushServiceTest {

    static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-12T10:00:00Z");

    SubmissionRepository submissions = mock(SubmissionRepository.class);
    ClipRepository clips = mock(ClipRepository.class);
    PushDeviceRepository devices = mock(PushDeviceRepository.class);
    PushSender push = mock(PushSender.class);
    PersonalPushService service = new PersonalPushService(submissions, clips, devices, push);

    static Submission submission(String status, Long clipId, String title) {
        return new Submission(7, 2, "سارة", "https://youtu.be/x", "youtube:x", null, null, 1L, "باب الصبر", null, null,
                null, null, status, NOW, NOW.plusDays(7), null, null, null, clipId, 1, null, title);
    }

    @BeforeEach
    void setUp() {
        when(push.configured()).thenReturn(true);
        when(push.sendToDevices(any(), anyString(), anyString(), any())).thenReturn(List.of());
    }

    @Test
    void accepted_toTheirPhones_withTheClip_andGoneTokensForgotten() {
        when(submissions.findById(7)).thenReturn(Optional.of(submission("accepted", 11L, null)));
        when(clips.findById(11)).thenReturn(Optional.of(new RankedClip(
                new ClipView(11, "معنى التوبة", null, 0, null, "u", true, "short",
                        new ClipView.VideoInfo(3, "youtube", "T", null, 600, null), null, List.of()), 0, true, false, null, null)));
        when(devices.tokensOf(2)).thenReturn(List.of("phone-a", "phone-b"));
        when(push.sendToDevices(any(), anyString(), anyString(), any())).thenReturn(List.of("phone-b"));

        assertThat(service.accepted(7)).isEqualTo(1);
        verify(push).sendToDevices(List.of("phone-a", "phone-b"), "قُبل اقتراحك", "«معنى التوبة» صار في سُبُل. شكرًا لك.",
                Map.of("type", "accepted", "submissionId", "7", "clipId", "11"));
        verify(devices).deleteTokens(List.of("phone-b"));
    }

    @Test
    void aNewSuggestion_toEveryAdmin_namingTheSenderAndTheTitle() {
        when(submissions.findById(7)).thenReturn(Optional.of(submission("pending", null, "سلسلة التوبة")));
        when(devices.adminTokens()).thenReturn(List.of("admin-phone"));
        assertThat(service.sent(7)).isEqualTo(1);
        verify(push).sendToDevices(List.of("admin-phone"), "اقتراح جديد ينتظر المراجعة", "سارة · «سلسلة التوبة»",
                Map.of("type", "review", "submissionId", "7"));

        when(submissions.findById(7)).thenReturn(Optional.of(submission("pending", null, null)));
        service.sent(7);
        verify(push).sendToDevices(List.of("admin-phone"), "اقتراح جديد ينتظر المراجعة", "سارة · باب الصبر",
                Map.of("type", "review", "submissionId", "7"));
    }

    @Test
    void nothing_withoutFirebase_withoutPhones_orWhenItNoLongerApplies() {
        when(submissions.findById(7)).thenReturn(Optional.of(submission("accepted", 11L, null)));
        when(devices.tokensOf(2)).thenReturn(List.of());
        assertThat(service.accepted(7)).isZero();

        when(devices.tokensOf(2)).thenReturn(List.of("phone-a"));
        when(push.configured()).thenReturn(false);
        assertThat(service.accepted(7)).isZero();

        when(push.configured()).thenReturn(true);
        when(submissions.findById(7)).thenReturn(Optional.of(submission("rejected", null, null)));
        assertThat(service.accepted(7)).isZero();
        assertThat(service.sent(7)).isZero();  // already decided: no "new suggestion"
        verify(push, never()).sendToDevices(any(), anyString(), anyString(), any());
    }

    @Test
    void registering_checksTheTokenAndThePlatform() {
        PushDeviceService devicesService = new PushDeviceService(devices, Clock.fixed(Instant.parse("2026-12-12T10:00:00Z"),
                ZoneOffset.UTC));
        devicesService.register(2, " token-1 ", "Android");
        verify(devices).save(2, "token-1", "android", NOW);
        assertThatThrownBy(() -> devicesService.register(2, " ", "ios"))
                .isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.fieldErrors()).containsKey("token"));
        assertThatThrownBy(() -> devicesService.register(2, "t", "web"))
                .isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.fieldErrors()).containsKey("platform"));
        devicesService.unregister(2, " token-1 ");
        verify(devices).delete(2, "token-1");
    }
}
