package app.subul.infrastructure.scheduling;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Keeps the server awake on Render's free plan (NEXT-TASKS N29): every few minutes it calls its own public address.
 * The call goes out and back in through Render, so Render counts it as a visit and never stops the server for
 * being idle; nobody waits ~30-60 s for a cold start any more. It calls {@code /actuator/health/liveness}, which
 * answers without the database, so Neon's free database can still suspend between real requests. Failures are
 * only logged (once when they start, once when they end): the next call tries again.
 */
@Component
class KeepAwakeJob {

    static final String PATH = "/actuator/health/liveness";
    private static final Logger log = LoggerFactory.getLogger(KeepAwakeJob.class);

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    /** Null when off. */
    private final URI target;
    private boolean failing;

    KeepAwakeJob(KeepAwakeSettings settings) {
        String base = settings.url().replaceAll("/+$", "");
        this.target = settings.active() ? URI.create(base + PATH) : null;
        if (target != null) {
            log.info("Keeping the server awake: calling {} every {} minutes", target, settings.everyMinutes());
        }
    }

    @Scheduled(fixedDelayString = "${app.keep-awake.every-minutes:10}",
            initialDelayString = "${app.keep-awake.every-minutes:10}", timeUnit = TimeUnit.MINUTES)
    void ping() {
        if (target == null) {
            return;
        }
        String problem;
        try {
            HttpRequest request = HttpRequest.newBuilder(target).timeout(Duration.ofSeconds(20)).GET().build();
            int status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            problem = status == 200 ? null : "answered " + status;
        } catch (IOException e) {
            problem = e.toString();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        if (problem != null && !failing) {
            log.warn("Keep-awake call to {} failed ({}); trying again in the next round", target, problem);
        } else if (problem == null && failing) {
            log.info("Keep-awake calls to {} work again", target);
        }
        failing = problem != null;
    }

    /** For tests: whether the last call failed. */
    boolean failing() {
        return failing;
    }
}
