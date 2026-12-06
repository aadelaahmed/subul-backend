package app.subul.web.site;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PublicPagesControllerTest {

    @Test
    void fillsInTheContactEmailEscaped() {
        String html = PublicPagesController.render("pages/delete-account.html", new SiteProperties("hi<x>@subul.app"));
        assertThat(html).contains("mailto:hi&lt;x&gt;@subul.app").doesNotContain("{{email}}").doesNotContain("<x>");
    }

    @Test
    void leavesTheContactLinesOutWithoutAnEmail() {
        for (String page : new String[] {"pages/privacy.html", "pages/delete-account.html"}) {
            String html = PublicPagesController.render(page, new SiteProperties(" "));
            assertThat(html).doesNotContain("{{email}}").doesNotContain("mailto:").doesNotContain("<!--contact-->");
            assertThat(html).contains("حسابي");
        }
    }
}
