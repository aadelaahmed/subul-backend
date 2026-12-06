package app.subul.application.account;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * The account rules under {@code app.auth.*}: which verified emails become admin on sign-in
 * ({@code SUBUL_ADMIN_EMAILS}), and whether the dev sign-in is on (the {@code dev} profile only). The
 * token and provider settings under the same prefix are the adapter's ({@code infrastructure.auth.AuthProperties}).
 */
@ConfigurationProperties("app.auth")
public record AccountSettings(
        @DefaultValue List<String> adminEmails,
        @DefaultValue("false") boolean devLoginEnabled) {
}
