package app.subul.application.broadcast;

import java.util.Map;

/**
 * Port: one notification to every phone that listens (one Firebase topic: the server keeps no device tokens).
 * Implemented by {@code infrastructure.push.FcmPushSender}.
 */
public interface PushSender {

    /** False when this server has no Firebase credentials: broadcasts are then only shown in the app. */
    boolean configured();

    /**
     * @param data what a tap opens (strings only, as Firebase requires), e.g. {@code clipId}
     * @throws PushFailedException when Firebase refuses it or cannot be reached
     */
    void sendToAll(String title, String body, Map<String, String> data);

    /** Firebase did not take the message; the text says why (shown to the admin). */
    class PushFailedException extends RuntimeException {

        public PushFailedException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
