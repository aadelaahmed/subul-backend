package app.subul.application.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import app.subul.domain.DomainException;

/** Keyset paging: opaque cursors and pages that know whether there is a next one. */
class PagingTest {

    @Test
    void cursorRoundTrips() {
        Cursor c = new Cursor(7, 42);
        assertThat(Cursor.decode(c.encode())).isEqualTo(c);
        assertThat(Cursor.decode(null)).isSameAs(Cursor.START);
        assertThatThrownBy(() -> Cursor.decode("not-a-cursor!!")).isInstanceOf(DomainException.class);
    }

    @Test
    void pageDropsTheExtraRowAndPointsAtTheLastItem() {
        Page<Integer> page = Page.of(List.of(1, 2, 3), 2, i -> new Cursor(i, i));
        assertThat(page.items()).containsExactly(1, 2);
        assertThat(Cursor.decode(page.nextCursor())).isEqualTo(new Cursor(2, 2));

        Page<Integer> last = Page.of(List.of(1, 2), 2, i -> new Cursor(i, i));
        assertThat(last.nextCursor()).isNull();
        assertThat(Page.clampLimit(null)).isEqualTo(20);
        assertThat(Page.clampLimit(500)).isEqualTo(100);
        assertThat(Page.clampLimit(0)).isEqualTo(1);
    }

    @Test
    void mapKeepsTheCursor() {
        Page<String> page = Page.of(List.of(1, 2, 3), 2, i -> new Cursor(i, i)).map(i -> "#" + i);
        assertThat(page.items()).containsExactly("#1", "#2");
        assertThat(Cursor.decode(page.nextCursor())).isEqualTo(new Cursor(2, 2));
    }
}
