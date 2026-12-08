package app.subul.domain.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/** What users get of a clip's picture: the link's, unless the admin switched it off. */
class ClipViewTest {

    static ClipView clip(String picture, boolean useVideoPicture) {
        return new ClipView(1, "T", null, 0, null, "u", true, "short",
                new ClipView.VideoInfo(3, "youtube", "V", "C", 600, picture), null, List.of(), useVideoPicture);
    }

    @Test
    void usersSeeTheLinkPictureWhenTheSwitchIsOn() {
        ClipView on = clip("https://i.ytimg.com/vi/x/hqdefault.jpg", true);
        assertThat(on.forUsers()).isSameAs(on);
    }

    @Test
    void usersGetNoPictureWhenItIsOff_soTheAppShowsSubulsOwn() {
        ClipView users = clip("https://i.ytimg.com/vi/x/hqdefault.jpg", false).forUsers();
        assertThat(users.video().thumbnailUrl()).isNull();
        assertThat(users.useVideoPicture()).isFalse();
        // Everything else is kept.
        assertThat(users.video().title()).isEqualTo("V");
        assertThat(users.video().durationSec()).isEqualTo(600);
        assertThat(users.title()).isEqualTo("T");
    }

    @Test
    void theOlderConstructorMeansOn() {
        ClipView old = new ClipView(1, "T", null, 0, null, "u", true, "short",
                new ClipView.VideoInfo(3, "youtube", null, null, null, "p"), null, List.of());
        assertThat(old.useVideoPicture()).isTrue();
        assertThat(old.forUsers().video().thumbnailUrl()).isEqualTo("p");
        assertThat(old.ownPicture()).isNull();
    }

    @Test
    void theClipsOwnPictureReachesUsers_evenWithTheLinkPictureSwitchedOff() {
        String own = ClipView.picturePath(1, 1733670000123L);
        ClipView clip = new ClipView(1, "T", null, 0, null, "u", true, "short",
                new ClipView.VideoInfo(3, "tiktok", "V", "C", 30, "p"), null, List.of(), false, own);
        ClipView users = clip.forUsers();
        assertThat(users.ownPicture()).isEqualTo("/api/v1/clips/1/picture?v=1733670000123");
        assertThat(users.video().thumbnailUrl()).isNull();
    }
}
