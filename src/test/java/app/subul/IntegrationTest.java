package app.subul;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.client.RestClient;

/**
 * Base for integration tests: the real app on a random port, real PostgreSQL in Docker, real security.
 * <p>
 * Every subclass has the same configuration, so Spring starts one context and one database for all of
 * them. Tests therefore share data: always create your own abwab, users and videos with {@link #unique}
 * and {@link #newVideoId}, and never assume a table is empty.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.auth.jwt-secret=integration-test-secret-0123456789abcdef",
        "app.auth.dev-login-enabled=true",
        "app.submissions.max-per-day=5",
        "app.youtube.api-key=",
        "app.oembed.enabled=false",  // tests never call SoundCloud or Spotify
        "app.link-pictures.enabled=false",  // nor TikTok, Instagram or Facebook (LinkPictureIT mocks yt-dlp)
        "app.cors.allowed-origins=http://localhost:*"})
@Import(TestcontainersConfig.class)
@SuppressWarnings({"rawtypes", "unchecked"})
public abstract class IntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger();
    private static final AtomicInteger ADDRESSES = new AtomicInteger();
    private static final String ID_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_-";

    @Value("${local.server.port}")
    int port;

    @Autowired
    protected JdbcClient jdbc;

    protected RestClient http;

    /**
     * The client address every call claims (Cloudflare's {@code CF-Connecting-IP}). Each test gets its
     * own, so the sign-in limit (20 at once per address) counts per test, not across the whole run.
     */
    protected String clientAddress = nextAddress();

    private static String nextAddress() {
        int n = ADDRESSES.getAndIncrement();
        return "198.18." + (n / 250) % 256 + "." + (n % 250 + 1);
    }

    @BeforeEach
    void setUpHttpClient() {
        http = RestClient.builder().baseUrl("http://localhost:" + port).build();
    }

    /** A status and a parsed JSON body (a Map for objects, a List for arrays, null when empty). */
    public record Res(int status, Object body) {

        public Map map() {
            return (Map) body;
        }

        public List list() {
            return (List) body;
        }

        public long id() {
            return ((Number) map().get("id")).longValue();
        }

        public Object get(String field) {
            return map().get(field);
        }
    }

    // ---------- HTTP ----------

    protected Res call(String method, String path, Object body, String token) {
        RestClient.RequestBodySpec spec = http.method(HttpMethod.valueOf(method))
                .uri(path)
                .accept(MediaType.APPLICATION_JSON, MediaType.APPLICATION_PROBLEM_JSON);
        spec = spec.header("CF-Connecting-IP", clientAddress);
        if (token != null) {
            spec = spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        if (body != null) {
            spec = spec.contentType(MediaType.APPLICATION_JSON).body(body);
        }
        ResponseEntity<Object> response = spec.retrieve()
                .onStatus(status -> true, (request, res) -> { })  // tests assert on every status themselves
                .toEntity(Object.class);
        return new Res(response.getStatusCode().value(), response.getBody());
    }

    /** Sends a browser-style CORS preflight and returns its status and Access-Control-Allow-Origin. */
    protected Map<String, Object> preflight(String path, String origin, String method) {
        ResponseEntity<Void> response = http.method(HttpMethod.OPTIONS)
                .uri(path)
                .header(HttpHeaders.ORIGIN, origin)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, method)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization,content-type")
                .retrieve()
                .onStatus(status -> true, (request, res) -> { })
                .toBodilessEntity();
        String allowed = response.getHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
        return Map.of("status", response.getStatusCode().value(), "allowOrigin", allowed == null ? "" : allowed);
    }

    protected Res get(String path, String token) {
        return call("GET", path, null, token);
    }

    protected Res get(String path) {
        return get(path, null);
    }

    protected Res post(String path, Object body, String token) {
        return call("POST", path, body, token);
    }

    protected Res put(String path, Object body, String token) {
        return call("PUT", path, body, token);
    }

    protected Res delete(String path, String token) {
        return call("DELETE", path, null, token);
    }

    // ---------- Fixtures ----------

    /** A 400 problem+json whose {@code errors} map names [field], as the app needs to mark the field. */
    protected static void assertFieldError(Res res, String field) {
        assertThat(res.status()).as(res.toString()).isEqualTo(400);
        assertThat(res.map()).containsKey("detail");
        assertThat((Map) res.get("errors")).as(res.toString()).containsKey(field);
    }

    /** A lowercase, slug-safe name nobody else in the test run uses. */
    protected static String unique(String prefix) {
        return prefix + "-" + SEQ.incrementAndGet() + "-" + ThreadLocalRandom.current().nextInt(100_000, 999_999);
    }

    /** A random, valid-looking YouTube id, so each test works on its own video. */
    protected static String newVideoId() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 11; i++) {
            sb.append(ID_CHARS.charAt(ThreadLocalRandom.current().nextInt(ID_CHARS.length())));
        }
        return sb.toString();
    }

    protected static String youtube(String videoId) {
        return "https://www.youtube.com/watch?v=" + videoId;
    }

    protected String login(String name, boolean admin) {
        Res r = post("/api/v1/auth/dev", Map.of("name", name, "admin", admin), null);
        if (r.status() != 200) {
            throw new IllegalStateException("dev login failed: " + r);
        }
        return (String) r.get("accessToken");
    }

    protected String newAdmin() {
        return login(unique("admin"), true);
    }

    protected String newUser() {
        return login(unique("user"), false);
    }

    /** Creates a bab and returns its id; its slug is in {@link #slugOf}. */
    protected long newBab(String admin, boolean published) {
        return newBab(admin, unique("bab"), published, 0);
    }

    protected long newBab(String admin, String slug, boolean published, int sortOrder) {
        Res r = post("/api/v1/admin/babs", Map.of("slug", slug, "name", "Bab " + slug, "sortOrder", sortOrder,
                "published", published), admin);
        if (r.status() != 201) {
            throw new IllegalStateException("create bab failed: " + r);
        }
        return r.id();
    }

    protected String slugOf(long babId) {
        return jdbc.sql("SELECT slug FROM babs WHERE id = :id").param("id", babId).query(String.class).single();
    }

    protected long newClip(String admin, String url, int startSec, long... babIds) {
        Res r = post("/api/v1/admin/clips", Map.of("length", "long", "url", url, "startSec", startSec, "title", "Clip at " + startSec,
                "babIds", java.util.Arrays.stream(babIds).boxed().toList()), admin);
        if (r.status() != 201) {
            throw new IllegalStateException("create clip failed: " + r);
        }
        return ((Number) ((Map) r.get("clip")).get("id")).longValue();
    }

    /** A clip with only an audio link (SoundCloud, Spotify, YouTube Music...). */
    protected long newAudioClip(String admin, String audioUrl, int startSec, long... babIds) {
        Res r = post("/api/v1/admin/clips", Map.of("length", "long", "audioUrl", audioUrl, "startSec", startSec,
                "title", "Audio at " + startSec, "babIds", java.util.Arrays.stream(babIds).boxed().toList()), admin);
        if (r.status() != 201) {
            throw new IllegalStateException("create audio clip failed: " + r);
        }
        return ((Number) ((Map) r.get("clip")).get("id")).longValue();
    }

    protected long newSource(String admin) {
        Res r = post("/api/v1/admin/sources", Map.of("name", unique("source")), admin);
        if (r.status() != 201) {
            throw new IllegalStateException("create source failed: " + r);
        }
        return r.id();
    }

    protected long submit(String user, String url, long babId) {
        Res r = post("/api/v1/submissions", Map.of("url", url, "babId", babId,
                "reason", "This clip explains the topic clearly."), user);
        if (r.status() != 201) {
            throw new IllegalStateException("submit failed: " + r);
        }
        return r.id();
    }

    protected static List<Long> ids(List items) {
        return items.stream().map(i -> ((Number) ((Map) i).get("id")).longValue()).toList();
    }

    protected static Map find(List items, String field, Object value) {
        return (Map) items.stream().filter(i -> value.equals(((Map) i).get(field))).findFirst().orElse(null);
    }
}
