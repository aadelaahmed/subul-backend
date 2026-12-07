package app.subul.application.catalog;

import static app.subul.TestFixtures.assertDomainError;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import app.subul.application.catalog.AddClipService.EditedClip;
import app.subul.application.catalog.AddClipService.NewClip;
import app.subul.application.catalog.ClipService.ClipFields;
import app.subul.application.catalog.ClipService.Links;
import app.subul.domain.DomainException;
import app.subul.domain.DomainException.Reason;
import app.subul.domain.catalog.LinkSites.Kind;
import app.subul.domain.catalog.Video;

/** An admin adds or edits a clip: what is checked first, and what reaches ClipService. */
class AddClipServiceTest {

    static final String LINK = "https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=75";
    static final String AUDIO = "https://soundcloud.com/show/episode-1#t=1:40";
    static final Video VIDEO = new Video(3, "youtube", "dQw4w9WgXcQ", "u", "T", null, 600, null, null, null);
    static final Video SOUND = new Video(4, "other", "https://soundcloud.com/show/episode-1",
            "https://soundcloud.com/show/episode-1", null, null, null, null, null, null);

    final VideoService videos = mock(VideoService.class);
    final ClipService clips = mock(ClipService.class);
    final AddClipService service = new AddClipService(videos, clips);

    static NewClip fromLink(String url, Integer startSec, String length) {
        return new NewClip(url, null, null, null, startSec, null, "عنوان", null, length, null, List.of(1L));
    }

    ClipFields sentFields(Links links, String sentUrl, String sentAudio) {
        ArgumentCaptor<ClipFields> fields = ArgumentCaptor.forClass(ClipFields.class);
        verify(clips).create(eq(links), fields.capture(), eq(7L),
                sentUrl == null ? isNull() : eq(sentUrl), sentAudio == null ? isNull() : eq(sentAudio));
        return fields.getValue();
    }

    @Test
    void anUnknownLengthIsRefusedBeforeAnyVideoIsLookedUp() {
        assertDomainError(() -> service.add(fromLink(LINK, null, "huge"), 7), Reason.INVALID);
        verifyNoInteractions(videos, clips);
    }

    @Test
    void atLeastOneLink_andNotBothUrlAndVideoId() {
        DomainException both = assertDomainError(() -> service.add(
                new NewClip(LINK, null, 5L, null, null, null, "T", null, null, null, List.of(1L)), 7), Reason.INVALID);
        assertThat(both.fieldErrors()).containsKey("url");
        DomainException none = assertDomainError(() -> service.add(
                new NewClip(" ", "  ", null, null, null, null, "T", null, null, null, List.of(1L)), 7), Reason.INVALID);
        assertThat(none.fieldErrors()).containsKey("url");
        verifyNoInteractions(videos, clips);
    }

    @Test
    void theStartComesFromTheLinkAndTheLinkIsPassedOn() {
        when(videos.resolve(LINK, null, Kind.VIDEO)).thenReturn(VIDEO);
        service.add(fromLink(LINK, null, null), 7);
        ClipFields f = sentFields(new Links(VIDEO, null), LINK, null);
        assertThat(f.startSec()).isEqualTo(75);
        assertThat(f.published()).isTrue();      // published unless the admin says otherwise
        assertThat(f.length()).isNull();         // computed by ClipService
    }

    @Test
    void aTypedStartWinsOverTheLink() {
        when(videos.resolve(LINK, null, Kind.VIDEO)).thenReturn(VIDEO);
        service.add(fromLink(LINK, 10, "long"), 7);
        ClipFields f = sentFields(new Links(VIDEO, null), LINK, null);
        assertThat(f.startSec()).isEqualTo(10);
        assertThat(f.length()).isEqualTo("long");
    }

    @Test
    void anExistingVideoStartsAtZeroAndHasNoLink() {
        when(videos.get(3)).thenReturn(VIDEO);
        service.add(new NewClip(null, null, 3L, null, null, 120, "T", null, null, false, List.of(1L)), 7);
        ClipFields f = sentFields(new Links(VIDEO, null), null, null);
        assertThat(f.startSec()).isZero();
        assertThat(f.endSec()).isEqualTo(120);
        assertThat(f.published()).isFalse();
        verify(videos, never()).resolve(any(), any(), any());
        verify(videos).get(anyLong());
    }

    @Test
    void anAudioOnlyClip_takesItsStartFromTheAudioLink() {
        when(videos.resolve(AUDIO, null, Kind.AUDIO)).thenReturn(SOUND);
        service.add(new NewClip(null, AUDIO, null, null, null, null, "T", null, null, null, List.of(1L)), 7);
        ClipFields f = sentFields(new Links(null, SOUND), null, AUDIO);
        assertThat(f.startSec()).isEqualTo(100);
    }

    @Test
    void bothLinks_theVideoLinksTimeWins() {
        when(videos.resolve(LINK, null, Kind.VIDEO)).thenReturn(VIDEO);
        when(videos.resolve(AUDIO, null, Kind.AUDIO)).thenReturn(SOUND);
        service.add(new NewClip(LINK, AUDIO, null, null, null, null, "T", null, null, null, List.of(1L)), 7);
        assertThat(sentFields(new Links(VIDEO, SOUND), LINK, AUDIO).startSec()).isEqualTo(75);
    }

    @Test
    void aRefusedAudioLinkLeavesNoVideoRowBehind() {
        doThrow(DomainException.invalid("audioUrl", "video site")).when(videos).requireAllowed(any(), eq(Kind.AUDIO));
        assertDomainError(() -> service.add(new NewClip(LINK, "https://youtu.be/dQw4w9WgXcQ", null, null, null, null,
                "T", null, null, null, List.of(1L)), 7), Reason.INVALID);
        verify(videos, never()).resolve(any(), any(), any());
        verifyNoInteractions(clips);
    }

    // ---------- edit ----------

    static ClipFields fields() {
        return new ClipFields(0, null, "T", null, null, true, List.of(1L));
    }

    @Test
    void anEditWithoutLinksKeepsThem() {
        when(clips.links(9)).thenReturn(new Links(VIDEO, SOUND));
        service.edit(9, new EditedClip(null, null, fields()));
        verify(clips).update(9, new Links(VIDEO, SOUND), fields());
        verify(videos, never()).resolve(any(), any(), any());
    }

    @Test
    void anEditAddsAnAudioLinkOrRemovesOne() {
        when(clips.links(9)).thenReturn(new Links(VIDEO, null));
        when(videos.resolve(AUDIO, null, Kind.AUDIO)).thenReturn(SOUND);
        service.edit(9, new EditedClip(null, AUDIO, fields()));
        verify(clips).update(9, new Links(VIDEO, SOUND), fields());

        when(clips.links(10)).thenReturn(new Links(VIDEO, SOUND));
        service.edit(10, new EditedClip("", null, fields()));
        verify(clips).update(10, new Links(null, SOUND), fields());
    }

    @Test
    void anEditCannotRemoveTheLastLink() {
        when(clips.links(9)).thenReturn(new Links(VIDEO, null));
        DomainException e = assertDomainError(() -> service.edit(9, new EditedClip(" ", null, fields())), Reason.INVALID);
        assertThat(e.fieldErrors()).containsKey("url");
        verify(clips, never()).update(anyLong(), any(Links.class), any());
    }
}
