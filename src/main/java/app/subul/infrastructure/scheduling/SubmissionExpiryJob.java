package app.subul.infrastructure.scheduling;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import app.subul.application.submission.SubmissionService;

/**
 * Every hour, pending suggestions past their review window become "expired". They are kept, not
 * deleted, so we can see how many go unreviewed. The review queue already hides them in between runs.
 */
@Component
class SubmissionExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(SubmissionExpiryJob.class);

    private final SubmissionService service;

    SubmissionExpiryJob(SubmissionService service) {
        this.service = service;
    }

    @Scheduled(cron = "0 5 * * * *")  // minute 5 of every hour
    void expire() {
        int expired = service.expireDue();
        if (expired > 0) {
            log.info("Expired {} unreviewed suggestion(s)", expired);
        }
    }
}
