package app.subul.infrastructure.persistence;

import static app.subul.TestFixtures.assertDomainError;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import app.subul.domain.DomainException;
import app.subul.domain.DomainException.Reason;

/** A write the database refuses leaves persistence as a 409 the app already knows how to say in Arabic. */
class SqlTest {

    @Test
    void aRefusedWriteBecomesAConflictWithTheWordsTheAppRecognises() {
        DomainException e = assertDomainError(() -> Sql.write(() -> {
            throw new DataIntegrityViolationException("duplicate key value violates unique constraint \"babs_slug_key\"");
        }), Reason.CONFLICT);
        // The app matches the start of this detail (messages.dart, conflictMessage): keep the words.
        assertThat(e.getMessage()).startsWith("This change conflicts with existing data");
        assertThat(e.getMessage()).isEqualTo(Sql.CONFLICT);
    }

    @Test
    void anAcceptedWritePassesItsResultThrough() {
        assertThat(Sql.write(() -> 1)).isEqualTo(1);
    }
}
