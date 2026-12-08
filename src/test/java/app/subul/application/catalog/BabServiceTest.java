package app.subul.application.catalog;

import static app.subul.TestFixtures.assertDomainError;
import static org.assertj.core.api.Assertions.assertThat;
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

import app.subul.domain.DomainException.Reason;
import app.subul.domain.catalog.Bab;

class BabServiceTest {

    final BabRepository babs = mock(BabRepository.class);
    final ClipRepository clips = mock(ClipRepository.class);
    final BabService service = new BabService(babs, clips);

    @BeforeEach
    void babOneHasThreeClips() {
        when(babs.findById(1)).thenReturn(Optional.of(new Bab(1, "tawba", "التوبة", null, 1, true, 3, 1, 1)));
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
        assertDomainError(() -> service.reorder(1, List.of(10L, 11L)), Reason.INVALID);             // missing one
        assertDomainError(() -> service.reorder(1, List.of(10L, 11L, 11L)), Reason.INVALID);        // duplicate
        assertDomainError(() -> service.reorder(1, List.of(10L, 11L, 12L, 13L)), Reason.INVALID);   // extra
        assertDomainError(() -> service.reorder(1, Arrays.asList(10L, 11L, null)), Reason.INVALID); // null
        verify(clips, never()).setSortOrder(anyLong(), anyLong(), anyInt());
    }

    @Test
    void unknownBabIsNotFound() {
        when(babs.update(org.mockito.ArgumentMatchers.eq(2L), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), anyInt(),
                org.mockito.ArgumentMatchers.anyBoolean())).thenReturn(0);
        when(babs.delete(2)).thenReturn(0);
        assertDomainError(() -> service.reorder(2, List.of()), Reason.NOT_FOUND);
        assertDomainError(() -> service.clipsOf(2), Reason.NOT_FOUND);
        assertDomainError(() -> service.get(2), Reason.NOT_FOUND);
        assertDomainError(() -> service.update(2, new BabService.BabFields("x", "X", null, 0, false)), Reason.NOT_FOUND);
        assertDomainError(() -> service.delete(2), Reason.NOT_FOUND);
    }

    @Test
    void deletingABab_deletesTheClipsOnlyInIt_andKeepsTheOthers() {
        when(clips.clipIdsOnlyIn(List.of(1L))).thenReturn(List.of(11L, 12L));

        BabService.DeleteResult result = service.delete(1);

        assertThat(result).isEqualTo(new BabService.DeleteResult(1, 2));
        verify(clips).delete(11L);
        verify(clips).delete(12L);
        verify(babs).delete(1L);
    }

    @Test
    void aDryRun_saysWhatWouldGo_andDeletesNothing() {
        when(babs.findById(2)).thenReturn(Optional.of(new Bab(2, "b", "B", null, 0, true, 0, 0, 0)));
        when(clips.clipIdsOnlyIn(List.of(1L, 2L))).thenReturn(List.of(11L));

        assertThat(service.delete(List.of(1L, 2L, 1L), true)).isEqualTo(new BabService.DeleteResult(2, 1));

        verify(clips, never()).delete(anyLong());
        verify(babs, never()).delete(anyLong());
    }

    @Test
    void anUnknownBabInTheList_deletesNothing() {
        when(babs.findById(9)).thenReturn(Optional.empty());
        assertDomainError(() -> service.delete(List.of(1L, 9L), false), Reason.NOT_FOUND);
        verify(clips, never()).delete(anyLong());
        verify(babs, never()).delete(anyLong());
    }

    @Test
    void anEmptyList_isRefused() {
        assertDomainError(() -> service.delete(List.of(), false), Reason.INVALID);
    }
}
