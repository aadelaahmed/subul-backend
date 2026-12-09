package app.subul.application.broadcast;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;

import app.subul.application.catalog.ClipRepository;
import app.subul.domain.DomainException;
import app.subul.domain.broadcast.Broadcast;
import app.subul.domain.catalog.RankedClip;

/**
 * An admin's message to every user (NEXT-TASKS N18, doc 43): saved, pushed to the phones through Firebase (one topic),
 * and shown in the app as an announcement for {@link BroadcastSettings#showFor()}, so people with notifications off see
 * it too. It may open a clip, which must be shown to users. A push that fails is kept with its reason; the broadcast
 * still shows in the app.
 */
@Service
public class BroadcastService {

    private final BroadcastRepository broadcasts;
    private final ClipRepository clips;
    private final PushSender push;
    private final BroadcastSettings settings;
    private final Clock clock;

    public BroadcastService(BroadcastRepository broadcasts, ClipRepository clips, PushSender push,
                            BroadcastSettings settings, Clock clock) {
        this.broadcasts = broadcasts;
        this.clips = clips;
        this.push = push;
        this.settings = settings;
        this.clock = clock;
    }

    /** {@code clipId} optional. */
    public record NewBroadcast(String title, String body, Long clipId) {
    }

    public Broadcast send(long adminId, NewBroadcast b) {
        String title = checked(b.title(), "title", Broadcast.TITLE_MAX, "Write a title");
        String body = checked(b.body(), "body", Broadcast.BODY_MAX, "Write the message");
        if (b.clipId() != null) {
            RankedClip clip = clips.findById(b.clipId())
                    .orElseThrow(() -> DomainException.invalid("clipId", "Unknown clip " + b.clipId()));
            if (!clip.published()) {
                throw DomainException.invalid("clipId", "This clip is hidden from users: show it first");
            }
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        if (broadcasts.countSince(now.minusDays(1)) >= settings.maxPerDay()) {
            throw DomainException.limitReached("At most " + settings.maxPerDay()
                    + " broadcasts in 24 hours, so people are not flooded. Try again later.");
        }
        long id = broadcasts.insert(title, body, b.clipId(), adminId, now);
        if (!push.configured()) {
            broadcasts.markPushed(id, false, "Push is not set up on this server (app.push)");
        } else {
            try {
                push.sendToAll(title, body, data(id, b.clipId()));
                broadcasts.markPushed(id, true, null);
            } catch (PushSender.PushFailedException e) {
                broadcasts.markPushed(id, false, e.getMessage());
            }
        }
        return broadcasts.findById(id).orElseThrow();
    }

    /** The admin's history, newest first. */
    public List<Broadcast> recent() {
        return broadcasts.recent(30);
    }

    /** What the app shows on its home screen: the newest broadcast of the last {@code showFor}, if any. */
    public Optional<Broadcast> announcement() {
        return broadcasts.latestSince(OffsetDateTime.now(clock).minus(settings.showFor()));
    }

    /** What a tap on the notification opens: the app reads {@code clipId}; {@code broadcastId} marks it as read. */
    static Map<String, String> data(long id, Long clipId) {
        Map<String, String> data = new LinkedHashMap<>();
        data.put("type", "broadcast");
        data.put("broadcastId", Long.toString(id));
        if (clipId != null) {
            data.put("clipId", Long.toString(clipId));
        }
        return data;
    }

    private static String checked(String text, String field, int max, String missing) {
        String t = text == null ? "" : text.strip();
        if (t.isEmpty()) {
            throw DomainException.invalid(field, missing);
        }
        if (t.length() > max) {
            throw DomainException.invalid(field, "At most " + max + " characters");
        }
        return t;
    }
}
