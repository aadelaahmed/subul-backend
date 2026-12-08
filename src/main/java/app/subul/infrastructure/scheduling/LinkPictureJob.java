package app.subul.infrastructure.scheduling;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import app.subul.application.catalog.LinkPictureRequests;
import app.subul.application.catalog.LinkPictureService;

/**
 * Fetches link pictures (doc 38): right after a TikTok, Instagram or Facebook link is saved in a clip, on a thread of
 * its own so the admin's request does not wait for yt-dlp; and at minute 6 of every hour, for links that failed and
 * are due again. Hourly, not more often, and just after the suggestions' hourly job (minute 5): the free database
 * sleeps when nothing asks it anything and every query wakes it, so both use the same waking.
 */
@Component
class LinkPictureJob implements LinkPictureRequests {

    private static final Logger log = LoggerFactory.getLogger(LinkPictureJob.class);

    private final LinkPictureService service;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "link-pictures");
        t.setDaemon(true);
        return t;
    });

    LinkPictureJob(LinkPictureService service) {
        this.service = service;
    }

    /** Once the clip is saved: before that, the run would not see it (and a rolled-back clip asks for nothing). */
    @Override
    public void wanted(long videoId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    worker.execute(LinkPictureJob.this::run);
                }
            });
        } else {
            worker.execute(this::run);
        }
    }

    @Scheduled(cron = "0 6 * * * *")
    void hourly() {
        run();
    }

    private void run() {
        try {
            LinkPictureService.Run run = service.fetchWanted();
            if (run.unavailable() != null) {
                log.info("Link pictures are off on this server: {}", run.unavailable());
            }
            if (run.kept() > 0) {
                log.info("Kept {} link picture(s)", run.kept());
            }
            run.failed().forEach(f -> log.info("No link picture: {}", f));
        } catch (RuntimeException e) {
            log.warn("Link pictures run failed: {}", e.toString());
        }
    }

    @PreDestroy
    void stop() {
        worker.shutdownNow();
    }
}
