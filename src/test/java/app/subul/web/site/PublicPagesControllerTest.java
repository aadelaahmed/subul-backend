package app.subul.web.site;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PublicPagesControllerTest {

    @Test
    void fillsInTheContactEmailEscaped() {
        String html = PublicPagesController.render("pages/delete-account.html", new SiteProperties("hi<x>@subul.app"));
        assertThat(html).contains("mailto:hi&lt;x&gt;@subul.app").doesNotContain("{{email}}").doesNotContain("<x>");
        // The store-listing fallback is only for a server without a contact email.
        assertThat(html).doesNotContain("متجر التطبيقات").doesNotContain("nocontact");
    }

    @Test
    void leavesTheContactLinesOutWithoutAnEmail() {
        for (String page : new String[] {"pages/privacy.html", "pages/delete-account.html"}) {
            String html = PublicPagesController.render(page, new SiteProperties(" "));
            assertThat(html).doesNotContain("{{email}}").doesNotContain("mailto:").doesNotContain("<!--contact-->");
            assertThat(html).doesNotContain("nocontact");
        }
        // N27: the app has no delete button, so without an email the page still says where to write.
        String delete = PublicPagesController.render("pages/delete-account.html", new SiteProperties(" "));
        assertThat(delete).contains("متجر التطبيقات").contains("app store").doesNotContain("«حسابي»");
        for (String page : new String[] {"pages/privacy.html", "pages/delete-account.html"}) {
            assertThat(PublicPagesController.render(page, new SiteProperties("a@subul.app"))).doesNotContain("حذف الحساب» داخل التطبيق");
        }
    }
}
