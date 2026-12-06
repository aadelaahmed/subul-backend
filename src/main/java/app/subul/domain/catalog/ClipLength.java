package app.subul.domain.catalog;

import java.util.List;

import app.subul.domain.DomainException;

/**
 * How long a clip is to watch: short, medium or long. Computed from the clip's span by {@link ClipLengths};
 * the admin picks it only when the span can't be known, and can change it at any time.
 * <p>
 * The minutes behind it (8 and 45 by default) are server settings: {@link LengthBands}.
 */
public final class ClipLength {

    public static final String SHORT = "short";
    public static final String MEDIUM = "medium";
    public static final String LONG = "long";

    /** In the order the app lists them. */
    public static final List<String> VALUES = List.of(SHORT, MEDIUM, LONG);

    private ClipLength() {
    }

    /** Null stays null (not given, e.g. "keep it" on an edit); anything else must be one of {@link #VALUES}. */
    public static String parse(String value, String field) {
        if (value == null) {
            return null;
        }
        String v = value.strip();
        if (!VALUES.contains(v)) {
            throw DomainException.invalid(field, field + " must be short, medium or long");
        }
        return v;
    }

    /** Like {@link #parse} but the value must be there: a 400 naming [field] when it is missing. */
    public static String require(String value, String field) {
        String v = parse(value, field);
        if (v == null) {
            throw DomainException.invalid(field, "Choose " + field + ": short, medium or long");
        }
        return v;
    }
}
