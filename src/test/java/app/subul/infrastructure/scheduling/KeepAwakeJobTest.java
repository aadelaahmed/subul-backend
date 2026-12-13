package app.subul.infrastructure.scheduling;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** N29: the server calls its own public address so Render's free plan never stops it; never the database's path. */
class KeepAwakeJobTest {

    private HttpServer server;
    private final List<String> calls = new CopyOnWriteArrayList<>();
    private volatile int status = 200;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            calls.add(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath());
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private String base() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @Test
    void callsTheLivenessPathOfItsOwnAddress() {
        KeepAwakeJob job = new KeepAwakeJob(new KeepAwakeSettings(true, base() + "/", 10)); // a trailing slash is fine
        job.ping();
        job.ping();
        assertThat(calls).containsExactly("GET /actuator/health/liveness", "GET /actuator/health/liveness");
        assertThat(job.failing()).isFalse();
    }

    @Test
    void doesNothingWithoutAnAddressOrWhenSwitchedOff() {
        new KeepAwakeJob(new KeepAwakeSettings(true, "  ", 10)).ping(); // the laptop and the tests: no RENDER_EXTERNAL_URL
        new KeepAwakeJob(new KeepAwakeSettings(false, base(), 10)).ping();
        assertThat(calls).isEmpty();
    }

    @Test
    void aFailingCallIsNotAnErrorAndTheNextOneRecovers() {
        KeepAwakeJob job = new KeepAwakeJob(new KeepAwakeSettings(true, base(), 10));
        status = 503;
        job.ping();
        assertThat(job.failing()).isTrue();
        status = 200;
        job.ping();
        assertThat(job.failing()).isFalse();

        KeepAwakeJob nowhere = new KeepAwakeJob(new KeepAwakeSettings(true, "http://127.0.0.1:1", 10));
        nowhere.ping(); // nothing listens there: logged, not thrown
        assertThat(nowhere.failing()).isTrue();
    }

    @Test
    void theIntervalMustStayUnderRendersFifteenMinutes() {
        assertThat(new KeepAwakeSettings(true, "x", 0).everyMinutes()).isEqualTo(10);
        assertThatThrownBy(() -> new KeepAwakeSettings(true, "x", 15)).hasMessageContaining("1 to 14");
        assertThatThrownBy(() -> new KeepAwakeSettings(true, "x", -1)).hasMessageContaining("1 to 14");
    }
}
