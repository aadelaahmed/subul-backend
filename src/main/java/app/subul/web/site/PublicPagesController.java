package app.subul.web.site;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

/**
 * The two public web pages Google Play needs links to: the privacy policy and how to delete an account.
 * Plain HTML from {@code resources/pages}, with the contact email filled in.
 */
@RestController
@Hidden
class PublicPagesController {

    private static final Pattern CONTACT_BLOCK = Pattern.compile("<!--contact-->.*?<!--/contact-->", Pattern.DOTALL);
    /** Shown only when no contact email is set: where to write instead (the store listing's developer email). */
    private static final Pattern NO_CONTACT_BLOCK = Pattern.compile("<!--nocontact-->.*?<!--/nocontact-->", Pattern.DOTALL);

    private final String privacy;
    private final String deleteAccount;

    PublicPagesController(SiteProperties site) {
        this.privacy = render("pages/privacy.html", site);
        this.deleteAccount = render("pages/delete-account.html", site);
    }

    @GetMapping(value = "/privacy", produces = MediaType.TEXT_HTML_VALUE)
    ResponseEntity<String> privacy() {
        return page(privacy);
    }

    @GetMapping(value = "/delete-account", produces = MediaType.TEXT_HTML_VALUE)
    ResponseEntity<String> deleteAccount() {
        return page(deleteAccount);
    }

    private static ResponseEntity<String> page(String html) {
        return ResponseEntity.ok()
                .contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8))
                .cacheControl(CacheControl.noCache())
                .body(html);
    }

    static String render(String path, SiteProperties site) {
        String html = read(path);
        if (site.hasContact()) {
            String email = HtmlUtils.htmlEscape(site.contactEmail().strip());
            return NO_CONTACT_BLOCK.matcher(html).replaceAll("").replace("{{email}}", email);
        }
        return CONTACT_BLOCK.matcher(html).replaceAll("").replace("<!--nocontact-->", "").replace("<!--/nocontact-->", "");
    }

    private static String read(String path) {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Missing page " + path, e);
        }
    }
}
