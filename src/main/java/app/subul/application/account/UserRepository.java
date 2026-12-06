package app.subul.application.account;

import java.util.Optional;

import app.subul.domain.account.User;

/** Port: where users are stored. Implemented in {@code infrastructure.persistence}. */
public interface UserRepository {

    /**
     * Creates the user on first sign-in, or refreshes name and email afterwards. {@code promoteToAdmin} can
     * only raise the role, never lower it: demoting is a deliberate database change.
     */
    User upsertOnLogin(String provider, String subject, String displayName, String email, boolean promoteToAdmin);

    Optional<User> findById(long id);

    /**
     * Deletes the user and their suggestions; clips accepted from them stay, unlinked.
     * @return rows removed
     */
    int delete(long id);
}
