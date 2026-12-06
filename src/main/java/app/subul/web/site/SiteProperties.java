package app.subul.web.site;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * What the public pages show ({@code app.site.*}). {@code contactEmail} (env SUBUL_CONTACT_EMAIL) is the
 * address in the privacy policy and on the account-deletion page; Google Play shows it too. Empty: the
 * pages leave the contact lines out.
 */
@ConfigurationProperties("app.site")
public record SiteProperties(String contactEmail) {

    public boolean hasContact() {
        return contactEmail != null && !contactEmail.isBlank();
    }
}
