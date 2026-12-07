package app.subul.application.catalog;

import static app.subul.TestFixtures.assertDomainError;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import app.subul.application.catalog.AddClipService.NewClip;
import app.subul.application.catalog.ClipService.ClipFields;
import app.subul.domain.DomainException;
import app.subul.domain.DomainException.Reason;
import app.subul.domain.catalog.Video;

/** An admin adds a clip from a link or an existing video: what is checked first, and what reaches ClipService. */
class AddClipServiceTest {

    static final String LINK = "https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=75";
    static final Video VIDEO = new Video(3, "youtube", "dQw4w9WgXcQ", "u", "T", null, 600, null, null, null);

    final VideoService videos = mock(VideoService.class);
    final ClipService clips = mock(ClipService.class);
    final AddClipService service = new AddClipService(videos, clips);

    static NewClip fromLink(String url, Integer startSec, String length) {
        return new NewClip(url, null, null, startSec, null, "عنوان", null, length, null, List.of(1L));
    }

    ClipFields sentFields(String sentUrl) {
        ArgumentCaptor<ClipFields> fields = ArgumentCaptor.forClass(ClipFields.class);
        verify(clips).create(eq(VIDEO), fields.capture(), eq(7L), sentUrl == null ? isNull() : eq(sentUrl));
        return fields.getValue();
    }

    @Test
    void anUnknownLengthIsRefusedBeforeAnyVideoIsLookedUp() {
        assertDomainError(() -> service.add(fromLink(LINK, null, "huge"), 7), Reason.INVALID);
        verifyNoInteractions(videos, clips);
    }

    @Test
    void exactlyOneOfUrlOrVideoId() {
        DomainException both = assertDomainError(() -> service.add(
                new NewClip(LINK, 5L, null, null, null, "T", null, null, null, List.of(1L)), 7), Reason.INVALID);
        assertThat(both.fieldErrors()).containsKey("url");
        assertDomainError(() -> service.add(
                new NewClip(" ", null, null, null, null, "T", null, null, null, List.of(1L)), 7), Reason.INVALID);
        verifyNoInteractions(videos, clips);
    }

    @Test
    void theStartComesFromTheLinkAndTheLinkIsPassedOn() {
        when(videos.resolve(LINK, null)).thenReturn(VIDEO);
        service.add(fromLink(LINK, null, null), 7);
        ClipFields f = sentFields(LINK);
        assertThat(f.startSec()).isEqualTo(75);
        assertThat(f.published()).isTrue();      // published unless the admin says otherwise
        assertThat(f.length()).isNull();         // computed by ClipService
    }

    @Test
    void aTypedStartWinsOverTheLink() {
        when(videos.resolve(LINK, null)).thenReturn(VIDEO);
        service.add(fromLink(LINK, 10, "long"), 7);
        ClipFields f = sentFields(LINK);
        assertThat(f.startSec()).isEqualTo(10);
        assertThat(f.length()).isEqualTo("long");
    }

    @Test
    void anExistingVideoStartsAtZeroAndHasNoLink() {
        when(videos.get(3)).thenReturn(VIDEO);
        service.add(new NewClip(null, 3L, null, null, 120, "T", null, null, false, List.of(1L)), 7);
        ClipFields f = sentFields(null);
        assertThat(f.startSec()).isZero();
        assertThat(f.endSec()).isEqualTo(120);
        assertThat(f.published()).isFalse();
        verify(videos, never()).resolve(any(), any());
        verify(videos).get(anyLong());
    }
}
