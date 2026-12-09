package app.subul.application.broadcast;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import app.subul.application.catalog.ClipRepository;
import app.subul.domain.DomainException;
import app.subul.domain.broadcast.Broadcast;
import app.subul.domain.catalog.RankedClip;

/** NEXT-TASKS N18: the checks, the daily limit, and what happens when the push works, fails or is not set up. */
class BroadcastServiceTest {

    static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    static final OffsetDateTime NOW_ODT = OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC);

    BroadcastRepository broadcasts = mock(BroadcastRepository.class);
    ClipRepository clips = mock(ClipRepository.class);
    PushSender push = mock(PushSender.class);
    BroadcastService service;

    @BeforeEach
    void setUp() {
        service = new BroadcastService(broadcasts, clips, push, new BroadcastSettings(5, Duration.ofDays(7)),
                Clock.fixed(NOW, ZoneOffset.UTC));
        when(broadcasts.insert(anyString(), anyString(), any(), any(), any())).thenReturn(9L);
        when(broadcasts.findById(9L)).thenReturn(Optional.of(
                new Broadcast(9, "عنوان", "نص", null, null, NOW_ODT, true, null)));
        when(push.configured()).thenReturn(true);
    }

    @Test
    void sends_trimmed_withTheClipToOpen_andMarksItPushed() {
        when(clips.findById(5L)).thenReturn(Optional.of(new RankedClip(null, 0, true, false, null, null)));
        service.send(1, new BroadcastService.NewBroadcast("  مقطع مهم  ", " شاهده ", 5L));

        verify(broadcasts).insert("مقطع مهم", "شاهده", 5L, 1L, NOW_ODT);
        verify(push).sendToAll("مقطع مهم", "شاهده", Map.of("type", "broadcast", "broadcastId", "9", "clipId", "5"));
        verify(broadcasts).markPushed(9, true, null);
    }

    @Test
    void aFailedPush_isKeptWithItsReason_andTheBroadcastStays() {
        doThrow(new PushSender.PushFailedException("Firebase answered 403: denied", null))
                .when(push).sendToAll(anyString(), anyString(), any());
        service.send(1, new BroadcastService.NewBroadcast("عنوان", "نص", null));
        verify(broadcasts).markPushed(9, false, "Firebase answered 403: denied");
    }

    @Test
    void withoutFirebase_itIsOnlyShownInTheApp() {
        when(push.configured()).thenReturn(false);
        service.send(1, new BroadcastService.NewBroadcast("عنوان", "نص", null));
        verify(push, never()).sendToAll(anyString(), anyString(), any());
        verify(broadcasts).markPushed(eq(9L), eq(false), anyString());
    }

    @Test
    void checks_titleBodyAndClip_beforeSavingAnything() {
        assertThatThrownBy(() -> service.send(1, new BroadcastService.NewBroadcast(" ", "نص", null)))
                .isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.fieldErrors()).containsKey("title"));
        assertThatThrownBy(() -> service.send(1, new BroadcastService.NewBroadcast("عنوان", "x".repeat(301), null)))
                .isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.fieldErrors()).containsKey("body"));
        when(clips.findById(6L)).thenReturn(Optional.of(new RankedClip(null, 0, false, false, null, null)));
        assertThatThrownBy(() -> service.send(1, new BroadcastService.NewBroadcast("عنوان", "نص", 6L)))
                .isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.fieldErrors()).containsKey("clipId"));
        assertThatThrownBy(() -> service.send(1, new BroadcastService.NewBroadcast("عنوان", "نص", 7L)))
                .isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.fieldErrors()).containsKey("clipId"));
        verify(broadcasts, never()).insert(anyString(), anyString(), any(), any(), any());
    }

    @Test
    void atMostFiveIn24Hours() {
        when(broadcasts.countSince(NOW_ODT.minusDays(1))).thenReturn(5);
        assertThatThrownBy(() -> service.send(1, new BroadcastService.NewBroadcast("عنوان", "نص", null)))
                .isInstanceOfSatisfying(DomainException.class,
                        e -> assertThat(e.reason()).isEqualTo(DomainException.Reason.LIMIT_REACHED));
        verify(push, never()).sendToAll(anyString(), anyString(), any());
    }

    @Test
    void theAnnouncement_isTheNewestOfTheLastWeek() {
        service.announcement();
        verify(broadcasts).latestSince(NOW_ODT.minusDays(7));
        verify(broadcasts, never()).insert(anyString(), anyString(), any(), anyLong(), isNull());
    }
}
