package app.subul.infrastructure.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import app.subul.application.broadcast.PushSender;

/**
 * NEXT-TASKS N18: the service account's signed token (checked with the matching public key), the access token kept
 * between sends, the FCM v1 message (topic, notification, data, Android channel, iOS sound), and Firebase's refusals
 * turned into a reason for the admin. A test key pair is made here; no real key is used.
 */
class FcmPushSenderTest {

    static final String TOKEN_URI = "https://oauth2.example/token";
    static final String FCM = "https://fcm.example";
    static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");

    KeyPair keys;
    MockRestServiceServer server;
    FcmPushSender sender;

    @BeforeEach
    void setUp() throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048);
        keys = g.generateKeyPair();
        String pem = "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(keys.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n";
        String credentials = """
                {"type":"service_account","project_id":"subul-test","client_email":"push@subul-test.iam.example",
                 "private_key":%s,"token_uri":"%s"}""".formatted(jsonString(pem), TOKEN_URI);
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        sender = new FcmPushSender(new PushProperties(null, credentials, "all-dev"), builder,
                Clock.fixed(NOW, ZoneOffset.UTC), FCM);
    }

    @Test
    void signsIn_thenSendsToTheTopic_andKeepsTheTokenForTheNextSend() throws Exception {
        server.expect(requestTo(TOKEN_URI))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(request -> {
                    String form = ((MockClientHttpRequest) request).getBodyAsString();
                    assertThat(form).startsWith("grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion=");
                    assertSignedBy(form.substring(form.indexOf("assertion=") + "assertion=".length()));
                })
                .andRespond(withSuccess("{\"access_token\":\"tok-1\",\"expires_in\":3599}", MediaType.APPLICATION_JSON));
        for (int i = 0; i < 2; i++) {
            server.expect(requestTo(FCM + "/v1/projects/subul-test/messages:send"))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(header("Authorization", "Bearer tok-1"))
                    .andExpect(jsonPath("$.message.topic").value("all-dev"))
                    .andExpect(jsonPath("$.message.notification.title").value("مقطع مهم"))
                    .andExpect(jsonPath("$.message.notification.body").value("شاهده الآن"))
                    .andExpect(jsonPath("$.message.data.clipId").value("5"))
                    .andExpect(jsonPath("$.message.android.notification.channel_id").value("broadcast"))
                    .andExpect(jsonPath("$.message.apns.payload.aps.sound").value("default"))
                    .andRespond(withSuccess("{\"name\":\"projects/subul-test/messages/1\"}", MediaType.APPLICATION_JSON));
        }

        sender.sendToAll("مقطع مهم", "شاهده الآن", Map.of("type", "broadcast", "clipId", "5"));
        sender.sendToAll("مقطع مهم", "شاهده الآن", Map.of("type", "broadcast", "clipId", "5"));
        server.verify();
    }

    @Test
    void firebaseRefusing_isAFailureWithItsReason() {
        server.expect(requestTo(TOKEN_URI))
                .andRespond(withSuccess("{\"access_token\":\"tok-1\",\"expires_in\":3599}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(FCM + "/v1/projects/subul-test/messages:send"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN).body("{\"error\":{\"status\":\"PERMISSION_DENIED\"}}")
                        .contentType(MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> sender.sendToAll("t", "b", Map.of()))
                .isInstanceOf(PushSender.PushFailedException.class)
                .hasMessageContaining("403")
                .hasMessageContaining("PERMISSION_DENIED");
    }

    /** N19: one message per phone on the «تنبيهات حسابي» channel; a phone Firebase no longer knows is reported, not fatal. */
    @Test
    void toPhones_oneMessageEach_andGonePhonesReported() {
        server.expect(requestTo(TOKEN_URI))
                .andRespond(withSuccess("{\"access_token\":\"tok-1\",\"expires_in\":3599}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(FCM + "/v1/projects/subul-test/messages:send"))
                .andExpect(jsonPath("$.message.token").value("phone-a"))
                .andExpect(jsonPath("$.message.topic").doesNotExist())
                .andExpect(jsonPath("$.message.android.notification.channel_id").value("account"))
                .andExpect(jsonPath("$.message.data.type").value("accepted"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(FCM + "/v1/projects/subul-test/messages:send"))
                .andExpect(jsonPath("$.message.token").value("phone-b"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND)
                        .body("{\"error\":{\"status\":\"NOT_FOUND\",\"details\":[{\"errorCode\":\"UNREGISTERED\"}]}}")
                        .contentType(MediaType.APPLICATION_JSON));

        assertThat(sender.sendToDevices(java.util.List.of("phone-a", "phone-b"), "قُبل اقتراحك", "شكرًا",
                Map.of("type", "accepted", "clipId", "5"))).containsExactly("phone-b");
        server.verify();
    }

    @Test
    void configuredOnlyWithCredentials_andBadOnesSayWhy() {
        assertThat(new FcmPushSender(new PushProperties(null, null, "all"), Clock.systemUTC()).configured()).isFalse();
        assertThat(new FcmPushSender(new PushProperties(" ", "", "all"), Clock.systemUTC()).configured()).isFalse();
        FcmPushSender broken = new FcmPushSender(new PushProperties(null, "{\"project_id\":\"x\"}", "all"),
                Clock.systemUTC());
        assertThat(broken.configured()).isTrue();
        assertThatThrownBy(() -> broken.sendToAll("t", "b", Map.of()))
                .isInstanceOf(PushSender.PushFailedException.class)
                .hasMessageContaining("client_email");
        FcmPushSender missingFile = new FcmPushSender(
                new PushProperties("C:/no/such/firebase-key.json", null, "all"), Clock.systemUTC());
        assertThatThrownBy(() -> missingFile.sendToAll("t", "b", Map.of()))
                .isInstanceOf(PushSender.PushFailedException.class)
                .hasMessageContaining("file");
    }

    /** The JWT is RS256, signed by the account's key, for FCM's scope and Google's token address. */
    void assertSignedBy(String jwt) {
        try {
            checkSignature(jwt);
        } catch (java.security.GeneralSecurityException e) {
            throw new AssertionError(e);
        }
    }

    void checkSignature(String jwt) throws java.security.GeneralSecurityException {
        String[] parts = jwt.split("\\.");
        assertThat(parts).hasSize(3);
        Signature rsa = Signature.getInstance("SHA256withRSA");
        rsa.initVerify(keys.getPublic());
        rsa.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
        assertThat(rsa.verify(Base64.getUrlDecoder().decode(parts[2]))).isTrue();
        String claims = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        assertThat(claims).contains("\"iss\":\"push@subul-test.iam.example\"")
                .contains("\"scope\":\"" + FcmPushSender.SCOPE + "\"")
                .contains("\"aud\":\"" + TOKEN_URI + "\"")
                .contains("\"exp\":" + (NOW.getEpochSecond() + 3600));
    }

    static String jsonString(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\n", "\\n") + "\"";
    }
}
