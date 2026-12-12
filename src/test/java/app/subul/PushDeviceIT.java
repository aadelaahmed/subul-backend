package app.subul;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * NEXT-TASKS N19: a signed-in phone registers its Firebase token; it moves to whoever signs in next on that phone; only
 * its owner can remove it; deleting the account removes its phones; signed out is 401. Accepting a suggestion and
 * sending one still work when Firebase is not set up (the tests have no key): the push is a bonus.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
class PushDeviceIT extends IntegrationTest {

    @Autowired
    JdbcClient jdbc;

    Long ownerOf(String token) {
        return jdbc.sql("SELECT user_id FROM push_devices WHERE token = :t").param("t", token).query(Long.class)
                .optional().orElse(null);
    }

    @Test
    void aPhoneRegisters_movesToTheNextAccount_andOnlyItsOwnerRemovesIt() {
        String token = "fcm-" + unique("phone");
        String sara = newUser();
        long saraId = ((Number) get("/api/v1/me", sara).get("id")).longValue();
        Res put = put("/api/v1/me/push-device", Map.of("token", token, "platform", "android"), sara);
        assertThat(put.status()).as(put.toString()).isEqualTo(204);
        assertThat(ownerOf(token)).isEqualTo(saraId);

        String omar = newUser();
        long omarId = ((Number) get("/api/v1/me", omar).get("id")).longValue();
        assertThat(put("/api/v1/me/push-device", Map.of("token", token, "platform", "android"), omar).status())
                .isEqualTo(204);
        assertThat(ownerOf(token)).as("the last account signed in on the phone").isEqualTo(omarId);

        assertThat(post("/api/v1/me/push-device/delete", Map.of("token", token), sara).status()).isEqualTo(204);
        assertThat(ownerOf(token)).as("Sara can't remove Omar's phone").isEqualTo(omarId);
        assertThat(post("/api/v1/me/push-device/delete", Map.of("token", token), omar).status()).isEqualTo(204);
        assertThat(ownerOf(token)).isNull();
    }

    @Test
    void checked_signedInOnly_andGoneWithTheAccount() {
        String user = newUser();
        assertThat(put("/api/v1/me/push-device", Map.of("token", " ", "platform", "android"), user).status())
                .isEqualTo(400);
        Res web = put("/api/v1/me/push-device", Map.of("token", "t", "platform", "web"), user);
        assertThat(web.status()).isEqualTo(400);
        assertThat((Map) web.get("errors")).containsKey("platform");
        assertThat(put("/api/v1/me/push-device", Map.of("token", "t", "platform", "ios"), null).status())
                .isEqualTo(401);

        String token = "fcm-" + unique("gone");
        assertThat(put("/api/v1/me/push-device", Map.of("token", token, "platform", "ios"), user).status())
                .isEqualTo(204);
        assertThat(delete("/api/v1/me", user).status()).isEqualTo(204);
        assertThat(ownerOf(token)).as("deleting the account deletes its phones").isNull();
    }

    @Test
    void suggestingAndAccepting_workWithoutFirebase() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        String user = newUser();
        assertThat(put("/api/v1/me/push-device", Map.of("token", "fcm-" + unique("u"), "platform", "android"), user)
                .status()).isEqualTo(204);
        Res sent = post("/api/v1/submissions", Map.of("url", youtube(newVideoId()), "babId", bab), user);
        assertThat(sent.status()).as(sent.toString()).isEqualTo(201);
        long id = ((Number) sent.get("id")).longValue();
        Res accepted = post("/api/v1/admin/submissions/" + id + "/accept",
                Map.of("title", "مقطع", "length", "long", "babIds", List.of(bab)), admin);
        assertThat(accepted.status()).as(accepted.toString()).isEqualTo(200);
    }
}
