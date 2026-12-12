package app.subul;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

/**
 * NEXT-TASKS N18: an admin's broadcast is saved, shown on the home screen (public), listed for admins with why the
 * phones were not reached (no Firebase in the tests), checked (title, body, a shown clip), admin only, and limited to a
 * few a day.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)  // the limit is used up last
class BroadcastIT extends IntegrationTest {

    Map broadcast(String title, String body, Long clipId) {
        Map<String, Object> b = new HashMap<>();
        b.put("title", title);
        b.put("body", body);
        b.put("clipId", clipId);
        return b;
    }

    @Test
    @Order(1)
    void anAdminsBroadcast_isShownToEveryone_andListedForAdmins() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long clip = newClip(admin, youtube(newVideoId()), 0, bab);

        Res sent = post("/api/v1/admin/broadcasts", broadcast("  مقطع مهم ", "شاهده الآن", clip), admin);
        assertThat(sent.status()).as(sent.toString()).isEqualTo(201);
        assertThat(sent.map()).containsEntry("title", "مقطع مهم").containsEntry("clipId", (int) clip)
                .containsEntry("pushed", false);
        assertThat((String) sent.get("pushError")).contains("not set up");
        assertThat((String) sent.get("clipTitle")).isNotBlank();

        Res shown = get("/api/v1/announcement");  // no token: public
        assertThat(shown.status()).isEqualTo(200);
        assertThat(shown.map()).containsEntry("id", sent.get("id")).containsEntry("body", "شاهده الآن")
                .doesNotContainKey("pushError");

        List list = (List) get("/api/v1/admin/broadcasts", admin).body();
        assertThat((Map) list.get(0)).containsEntry("id", sent.get("id"));
    }

    @Test
    @Order(2)
    void checked_andAdminOnly() {
        String admin = newAdmin();
        long bab = newBab(admin, true);
        long hidden = newClip(admin, youtube(newVideoId()), 0, bab);
        assertThat(put("/api/v1/admin/clips/" + hidden + "/published", Map.of("published", false), admin).status())
                .isEqualTo(200);

        assertThat(post("/api/v1/admin/broadcasts", broadcast(" ", "نص", null), admin).status()).isEqualTo(400);
        assertThat(post("/api/v1/admin/broadcasts", broadcast("عنوان", "ن".repeat(301), null), admin).status())
                .isEqualTo(400);
        Res hiddenClip = post("/api/v1/admin/broadcasts", broadcast("عنوان", "نص", hidden), admin);
        assertThat(hiddenClip.status()).isEqualTo(400);
        assertThat((Map) hiddenClip.get("errors")).containsKey("clipId");

        String user = newUser();
        assertThat(post("/api/v1/admin/broadcasts", broadcast("عنوان", "نص", null), user).status()).isEqualTo(403);
        assertThat(get("/api/v1/admin/broadcasts", user).status()).isEqualTo(403);
    }

    @Test
    @Order(3)
    void atMostFiveIn24Hours() {
        String admin = newAdmin();
        int sent = 0;
        int refused = 0;
        for (int i = 0; i < 6; i++) {
            int status = post("/api/v1/admin/broadcasts", broadcast("عنوان " + i, "نص", null), admin).status();
            if (status == 201) {
                sent++;
            } else if (status == 429) {
                refused++;
            }
        }
        assertThat(refused).as("sent %d", sent).isGreaterThanOrEqualTo(1);
        assertThat(sent).isLessThanOrEqualTo(5);
    }
}
