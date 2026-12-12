package app.subul.application.notification;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import app.subul.application.broadcast.PushSender;
import app.subul.application.catalog.ClipRepository;
import app.subul.application.submission.SubmissionRepository;
import app.subul.domain.submission.Submission;

/**
 * The personal notifications of NEXT-TASKS N19 (Adel, 12 Dec): «قُبل اقتراحك» to the person whose suggestion was accepted,
 * and «اقتراح جديد ينتظر المراجعة» to every admin, one per suggestion, right away. Each goes to the phones registered for
 * that account ({@link PushDeviceService}); tokens Firebase says are gone are forgotten. Run after the change is saved
 * (see {@code PersonalPushes}); nothing here can fail the user's request. Each method returns how many phones it was
 * sent to (0 when push is off or nobody has a phone registered).
 */
@Service
public class PersonalPushService {

    private final SubmissionRepository submissions;
    private final ClipRepository clips;
    private final PushDeviceRepository devices;
    private final PushSender push;

    public PersonalPushService(SubmissionRepository submissions, ClipRepository clips, PushDeviceRepository devices,
                               PushSender push) {
        this.submissions = submissions;
        this.clips = clips;
        this.devices = devices;
        this.push = push;
    }

    public int accepted(long submissionId) {
        Submission s = submissions.findById(submissionId).orElse(null);
        if (s == null || !"accepted".equals(s.status()) || s.clipId() == null) {
            return 0;
        }
        String clipTitle = clips.findById(s.clipId()).map(c -> c.clip().title()).orElse(null);
        String body = clipTitle == null ? "أُضيف إلى سُبُل. شكرًا لك."
                : "«" + clipTitle + "» صار في سُبُل. شكرًا لك.";
        Map<String, String> data = new LinkedHashMap<>();
        data.put("type", "accepted");
        data.put("submissionId", Long.toString(s.id()));
        data.put("clipId", Long.toString(s.clipId()));
        return send(devices.tokensOf(s.userId()), "قُبل اقتراحك", body, data);
    }

    public int sent(long submissionId) {
        Submission s = submissions.findById(submissionId).orElse(null);
        if (s == null || !Submission.PENDING.equals(s.status())) {
            return 0;
        }
        String what = s.title() != null ? "«" + s.title() + "»" : s.babName();
        Map<String, String> data = new LinkedHashMap<>();
        data.put("type", "review");
        data.put("submissionId", Long.toString(s.id()));
        return send(devices.adminTokens(), "اقتراح جديد ينتظر المراجعة", s.userName() + " · " + what, data);
    }

    private int send(List<String> tokens, String title, String body, Map<String, String> data) {
        if (tokens.isEmpty() || !push.configured()) {
            return 0;
        }
        List<String> gone = push.sendToDevices(tokens, title, body, data);
        if (!gone.isEmpty()) {
            devices.deleteTokens(gone);
        }
        return tokens.size() - gone.size();
    }
}
