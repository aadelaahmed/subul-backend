package app.subul.bab;

import static org.assertj.core.api.Assertions.assertThat;
import static app.subul.TestFixtures.assertApiError;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import app.subul.clip.ClipRepository;

class BabServiceTest {

    final BabRepository babs = mock(BabRepository.class);
    final ClipRepository clips = mock(ClipRepository.class);
    final BabService service = new BabService(babs, clips);

    @BeforeEach
    void babOneHasThreeClips() {
        when(babs.findById(1)).thenReturn(Optional.of(new BabRepository.BabRow(1, "tawba", "التوبة", null, 1, true, 3, 1, 1)));
        when(babs.findById(2)).thenReturn(Optional.empty());
        when(clips.clipIdsInBab(1)).thenReturn(List.of(10L, 11L, 12L));
    }

    @Test
    void reorderSetsPositionsFirstToLast() {
        service.reorder(1, List.of(12L, 10L, 11L));
        verify(clips).setSortOrder(12, 1, 1);
        verify(clips).setSortOrder(10, 1, 2);
        verify(clips).setSortOrder(11, 1, 3);
    }

    @Test
    void reorderMustNameEveryClipExactlyOnce() {
        assertApiError(() -> service.reorder(1, List.of(10L, 11L)), HttpStatus.BAD_REQUEST);             // missing one
        assertApiError(() -> service.reorder(1, List.of(10L, 11L, 11L)), HttpStatus.BAD_REQUEST);        // duplicate
        assertApiError(() -> service.reorder(1, List.of(10L, 11L, 12L, 13L)), HttpStatus.BAD_REQUEST);   // extra
        assertApiError(() -> service.reorder(1, Arrays.asList(10L, 11L, null)), HttpStatus.BAD_REQUEST); // null
        verify(clips, never()).setSortOrder(anyLong(), anyLong(), anyInt());
    }

    @Test
    void unknownBabIsNotFound() {
        when(babs.update(org.mockito.ArgumentMatchers.eq(2L), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), anyInt(),
                org.mockito.ArgumentMatchers.anyBoolean())).thenReturn(0);
        when(babs.delete(2)).thenReturn(0);
        assertApiError(() -> service.reorder(2, List.of()), HttpStatus.NOT_FOUND);
        assertApiError(() -> service.clipsOf(2), HttpStatus.NOT_FOUND);
        assertApiError(() -> service.get(2), HttpStatus.NOT_FOUND);
        assertApiError(() -> service.update(2, new BabService.BabFields("x", "X", null, 0, false)), HttpStatus.NOT_FOUND);
        assertApiError(() -> service.delete(2), HttpStatus.NOT_FOUND);
    }

    @Test
    void aBabThatIsTheOnlyBabOfAClipCannotBeDeleted() {
        when(clips.clipIdsOnlyInBab(1)).thenReturn(List.of(11L));
        var e = assertApiError(() -> service.delete(1), HttpStatus.CONFLICT);
        assertThat(e.getMessage()).startsWith("1 clip(s) are only in this bab");
        verify(babs, never()).delete(anyLong());
    }

    @Test
    void aBabWhoseClipsAreAlsoElsewhereIsDeleted() {
        when(clips.clipIdsOnlyInBab(1)).thenReturn(List.of());
        when(babs.delete(1)).thenReturn(1);
        service.delete(1);
        verify(babs).delete(1);
    }
}
