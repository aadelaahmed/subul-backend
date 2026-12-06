package app.subul.domain.account;

/**
 * The name to show for a user. Never null or blank, so clients can rely on it.
 * <p>
 * The stored {@code users.display_name} stays nullable on purpose: providers may omit the name (Google
 * without the profile scope, Apple after the first sign-in), and storing a made-up name would stop a
 * real one from replacing it later. The fallback is applied when reading instead.
 */
public final class DisplayNames {

    /** Shown when we know neither a name nor an email. Arabic for "user". */
    public static final String FALLBACK = "مستخدم";

    private DisplayNames() {
    }

    /** The name if present, else the part of the email before '@', else {@link #FALLBACK}. */
    public static String of(String displayName, String email) {
        if (displayName != null && !displayName.isBlank()) {
            return displayName.strip();
        }
        if (email != null) {
            int at = email.indexOf('@');
            String local = (at < 0 ? email : email.substring(0, at)).strip();
            if (!local.isEmpty()) {
                return local;
            }
        }
        return FALLBACK;
    }

    /** A name from a provider or a client, or null when it is blank: blank must not overwrite a real name. */
    public static String clean(String name) {
        return name == null || name.isBlank() ? null : name.strip();
    }
}
