package app.subul.infrastructure.scheduling;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import app.subul.application.broadcast.PushSender;
import app.subul.application.notification.PersonalPushService;
import app.subul.application.submission.PersonalPushes;

/**
 * Sends the personal notifications of NEXT-TASKS N19 once the change is saved (a rolled-back decision sends nothing),
 * on a thread of its own so the user never waits for Firebase, and never fails their request because of it.
 */
@Component
class PersonalPushJob implements PersonalPushes {

    private static final Logger log = LoggerFactory.getLogger(PersonalPushJob.class);

    private final PersonalPushService service;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "personal-push");
        t.setDaemon(true);
        return t;
    });

    PersonalPushJob(PersonalPushService service) {
        this.service = service;
    }

    @Override
    public void suggestionAccepted(long submissionId) {
        afterCommit(() -> service.accepted(submissionId), "accepted suggestion " + submissionId);
    }

    @Override
    public void suggestionSent(long submissionId) {
        afterCommit(() -> service.sent(submissionId), "new suggestion " + submissionId);
    }

    private void afterCommit(java.util.function.IntSupplier send, String what) {
        Runnable run = () -> {
            try {
                int phones = send.getAsInt();
                if (phones > 0) {
                    log.info("Personal notification for {}: {} phone(s)", what, phones);
                }
            } catch (PushSender.PushFailedException | org.springframework.dao.DataAccessException e) {
                log.warn("Personal notification for {} not sent: {}", what, e.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    worker.execute(run);
                }
            });
        } else {
            worker.execute(run);
        }
    }
}
