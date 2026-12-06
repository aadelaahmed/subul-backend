package app.subul.application.account;

/**
 * Port: checks the ID tokens the app gets from "Sign in with Google" and "Sign in with Apple".
 * Implemented by {@code infrastructure.auth.IdTokenVerifier}. A provider that is not set up answers
 * {@code DomainException} UNAVAILABLE; a bad token, UNAUTHENTICATED.
 */
public interface IdentityVerifier {

    /** The parts of a verified ID token we keep. {@code email} is null unless the provider verified it. */
    record Identity(String subject, String email, String name) {
    }

    Identity verifyGoogle(String idToken);

    Identity verifyApple(String idToken);
}
