package app.subul.domain.account;

/**
 * Someone who signed in with Google or Apple. {@code displayName} may be null (providers may omit it):
 * show {@link DisplayNames#of(String, String)} instead. {@code role} is "user" or "admin".
 */
public record User(long id, String provider, String displayName, String email, String role) {

    public boolean isAdmin() {
        return "admin".equals(role);
    }
}
