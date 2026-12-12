package app.subul.application.broadcast;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Port: notifications through Firebase: one to every phone that listens (a topic, no device list: broadcasts, N18), or
 * one to given phones (personal notifications, N19). Implemented by {@code infrastructure.push.FcmPushSender}.
 */
public interface PushSender {

    /** False when this server has no Firebase credentials: broadcasts are then only shown in the app. */
    boolean configured();

    /**
     * @param data what a tap opens (strings only, as Firebase requires), e.g. {@code clipId}
     * @throws PushFailedException when Firebase refuses it or cannot be reached
     */
    void sendToAll(String title, String body, Map<String, String> data);

    /**
     * One message to each of these phones (personal notifications, N19), on the app's «تنبيهات حسابي» channel.
     *
     * @return the tokens Firebase says no longer exist (the app was removed, or the token renewed), to forget
     * @throws PushFailedException when Firebase refuses for another reason or cannot be reached
     */
    List<String> sendToDevices(Collection<String> tokens, String title, String body, Map<String, String> data);

    /** Firebase did not take the message; the text says why (shown to the admin). */
    class PushFailedException extends RuntimeException {

        public PushFailedException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
