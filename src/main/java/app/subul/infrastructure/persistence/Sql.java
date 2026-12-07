package app.subul.infrastructure.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;

import app.subul.domain.DomainException;

/** Small helpers for plain JDBC: guarded writes and reading nullable columns. */
final class Sql {

    private static final Logger log = LoggerFactory.getLogger(Sql.class);

    /**
     * The detail of every refused write. The app recognises it by its start ("This change conflicts with existing
     * data") and shows its own Arabic, so keep the words.
     */
    static final String CONFLICT =
            "This change conflicts with existing data (duplicate value, or the row is still in use).";

    private Sql() {
    }

    /**
     * Runs one write. When the database refuses it on a constraint (a taken slug, a row still referenced, a CHECK),
     * the caller gets a CONFLICT {@link DomainException} (409) instead of a Spring exception, so nothing outside
     * this package needs to know about the database. Every write in the {@code Jdbc*Repository} classes goes
     * through here; no constraint is DEFERRABLE, so a violation always surfaces at the statement.
     */
    static <T> T write(Supplier<T> statement) {
        try {
            return statement.get();
        } catch (DataIntegrityViolationException e) {
            log.info("Integrity violation: {}", e.getMostSpecificCause().getMessage());
            throw new DomainException(DomainException.Reason.CONFLICT, CONFLICT);
        }
    }

    static Integer nullableInt(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }

    static Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    static OffsetDateTime timestamp(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, OffsetDateTime.class);
    }
}
