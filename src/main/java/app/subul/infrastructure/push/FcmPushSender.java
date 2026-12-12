package app.subul.infrastructure.push;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import app.subul.application.broadcast.PushSender;

/**
 * Sends a notification to one Firebase Cloud Messaging topic with FCM's HTTP v1 API (NEXT-TASKS N18). It signs in as
 * the Firebase project's service account the standard OAuth 2.0 way: a JWT signed with the account's private key
 * (RS256, the JDK's own crypto, no Google library) is exchanged for an access token, kept until shortly before it
 * expires. The message carries a notification (the phone shows it, even with the app closed), the tap data, and per
 * platform: Android on the {@code broadcast} channel the app creates, iOS with the default sound.
 */
@Component
public class FcmPushSender implements PushSender {

    private static final Logger log = LoggerFactory.getLogger(FcmPushSender.class);
    static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
    static final String FCM = "https://fcm.googleapis.com";
    static final String CHANNEL = "broadcast";
    /** Personal notifications (N19): the app's «تنبيهات حسابي» channel. */
    static final String ACCOUNT_CHANNEL = "account";

    private final PushProperties config;
    private final RestClient http;
    private final Clock clock;
    private final String fcmBase;
    private final JsonMapper json = JsonMapper.builder().build();

    private ServiceAccount account;   // read once, when first needed
    private String token;
    private Instant tokenUntil = Instant.EPOCH;

    @Autowired
    public FcmPushSender(PushProperties config, Clock clock) {
        this(config, RestClient.builder().requestFactory(timeouts()), clock, FCM);
    }

    /** Tests pass a builder bound to a mock server. */
    FcmPushSender(PushProperties config, RestClient.Builder builder, Clock clock, String fcmBase) {
        this.config = config == null ? new PushProperties(null, null, "all") : config;
        this.http = builder.build();
        this.clock = clock;
        this.fcmBase = fcmBase;
    }

    private static SimpleClientHttpRequestFactory timeouts() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(Duration.ofSeconds(5));
        f.setReadTimeout(Duration.ofSeconds(10));
        return f;
    }

    @Override
    public boolean configured() {
        return notBlank(config.credentials()) || notBlank(config.credentialsFile());
    }

    @Override
    public synchronized void sendToAll(String title, String body, Map<String, String> data) {
        Map<String, Object> message = message(title, body, data, CHANNEL);
        message.put("topic", config.topic());
        post(message);
        log.info("Broadcast pushed to topic {}", config.topic());
    }

    @Override
    public synchronized List<String> sendToDevices(Collection<String> tokens, String title, String body,
                                                   Map<String, String> data) {
        List<String> gone = new ArrayList<>();
        for (String device : tokens) {
            Map<String, Object> message = message(title, body, data, ACCOUNT_CHANNEL);
            message.put("token", device);
            try {
                post(message);
            } catch (PushFailedException e) {
                if (isGone(e)) {
                    gone.add(device);
                } else {
                    throw e;
                }
            }
        }
        log.info("Personal notification sent to {} phone(s), {} gone", tokens.size() - gone.size(), gone.size());
        return gone;
    }

    /** FCM's answer for a token that no longer exists: 404 UNREGISTERED, or 400 about the token itself. */
    static boolean isGone(PushFailedException e) {
        if (!(e.getCause() instanceof RestClientResponseException r)) {
            return false;
        }
        String answer = r.getResponseBodyAsString();
        return r.getStatusCode().value() == 404 || answer.contains("UNREGISTERED")
                || (r.getStatusCode().value() == 400 && answer.contains("registration token"));
    }

    private static Map<String, Object> message(String title, String body, Map<String, String> data, String channel) {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("notification", Map.of("title", title, "body", body));
        message.put("data", data);
        message.put("android", Map.of("priority", "high",
                "notification", Map.of("channel_id", channel, "icon", "ic_notification", "sound", "default")));
        message.put("apns", Map.of("payload", Map.of("aps", Map.of("sound", "default"))));
        return message;
    }

    private void post(Map<String, Object> message) {
        ServiceAccount sa = account();
        try {
            http.post()
                    .uri(fcmBase + "/v1/projects/{project}/messages:send", sa.projectId())
                    .header("Authorization", "Bearer " + accessToken(sa))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("message", message))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 401) {
                tokenUntil = Instant.EPOCH;  // ask for a new token next time
            }
            throw new PushFailedException("Firebase answered " + e.getStatusCode().value() + ": "
                    + shorten(e.getResponseBodyAsString()), e);
        } catch (RestClientException e) {
            throw new PushFailedException("Firebase could not be reached: " + e.getMessage(), e);
        }
    }

    /** An OAuth access token for FCM, asked again a minute before it expires. */
    private String accessToken(ServiceAccount sa) {
        Instant now = clock.instant();
        if (token != null && now.isBefore(tokenUntil)) {
            return token;
        }
        String form = "grant_type=" + URLEncoder.encode("urn:ietf:params:oauth:grant-type:jwt-bearer", StandardCharsets.UTF_8)
                + "&assertion=" + signedJwt(sa, now);
        try {
            TokenResponse r = http.post()
                    .uri(sa.tokenUri())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(TokenResponse.class);
            if (r == null || r.accessToken() == null) {
                throw new PushFailedException("Google gave no access token", null);
            }
            token = r.accessToken();
            tokenUntil = now.plusSeconds(Math.max(60, r.expiresIn() - 60));
            return token;
        } catch (RestClientResponseException e) {
            throw new PushFailedException("Google refused the service account (" + e.getStatusCode().value() + "): "
                    + shorten(e.getResponseBodyAsString()), e);
        } catch (RestClientException e) {
            throw new PushFailedException("Google could not be reached: " + e.getMessage(), e);
        }
    }

    /** The service account's assertion: {@code header.claims.signature}, base64url, RS256. */
    String signedJwt(ServiceAccount sa, Instant now) {
        Base64.Encoder b64 = Base64.getUrlEncoder().withoutPadding();
        String header = b64.encodeToString("{\"alg\":\"RS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("iss", sa.clientEmail());
        claims.put("scope", SCOPE);
        claims.put("aud", sa.tokenUri());
        claims.put("iat", now.getEpochSecond());
        claims.put("exp", now.getEpochSecond() + 3600);
        String payload = b64.encodeToString(json.writeValueAsBytes(claims));
        try {
            Signature rsa = Signature.getInstance("SHA256withRSA");
            rsa.initSign(privateKey(sa.privateKey()));
            rsa.update((header + "." + payload).getBytes(StandardCharsets.US_ASCII));
            return header + "." + payload + "." + b64.encodeToString(rsa.sign());
        } catch (GeneralSecurityException e) {
            throw new PushFailedException("The service account's private key can't be used: " + e.getMessage(), e);
        }
    }

    static PrivateKey privateKey(String pem) throws GeneralSecurityException {
        String base64 = pem.replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
    }

    /** Read once: from the JSON value, else from the file. Its contents are never logged. */
    private ServiceAccount account() {
        if (account != null) {
            return account;
        }
        String text;
        try {
            text = notBlank(config.credentials()) ? config.credentials()
                    : Files.readString(Path.of(config.credentialsFile().strip()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new PushFailedException("The Firebase credentials file can't be read (app.push.credentials-file)", e);
        }
        try {
            ServiceAccount sa = json.readValue(text, ServiceAccount.class);
            if (!notBlank(sa.projectId()) || !notBlank(sa.clientEmail()) || !notBlank(sa.privateKey())) {
                throw new PushFailedException("The Firebase credentials miss project_id, client_email or private_key", null);
            }
            account = sa.tokenUri() == null ? new ServiceAccount(sa.projectId(), sa.clientEmail(), sa.privateKey(),
                    "https://oauth2.googleapis.com/token") : sa;
            return account;
        } catch (JacksonException e) {
            throw new PushFailedException("The Firebase credentials are not a service account JSON", e);
        }
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static String shorten(String s) {
        String t = s == null ? "" : s.replaceAll("\\s+", " ").strip();
        return t.length() > 300 ? t.substring(0, 300) + "…" : t;
    }

    /** The fields of a Google service account key file that signing needs. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record ServiceAccount(@JsonProperty("project_id") String projectId,
                          @JsonProperty("client_email") String clientEmail,
                          @JsonProperty("private_key") String privateKey,
                          @JsonProperty("token_uri") String tokenUri) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TokenResponse(@JsonProperty("access_token") String accessToken,
                         @JsonProperty("expires_in") long expiresIn) {
    }
}
