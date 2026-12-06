package app.subul.infrastructure.auth;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Set;
import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.stereotype.Component;

import app.subul.application.account.AccountSettings;

/**
 * Stops the app from starting when dev login is on and the database is not on this machine.
 * <p>
 * {@code POST /api/v1/auth/dev} hands out tokens, admin ones included, to anyone who asks. It exists
 * for local work and tests (always a local database). A real database (Neon, Render...) together with
 * dev login means the {@code dev} profile or {@code app.auth.dev-login-enabled} leaked into a real
 * deployment, so we refuse to start rather than expose it.
 */
@Component
class DevLoginGuard implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(DevLoginGuard.class);
    private static final Set<String> LOCAL_HOSTS = Set.of("localhost", "127.0.0.1", "::1", "[::1]");

    private final AccountSettings settings;
    private final DataSource dataSource;

    DevLoginGuard(AccountSettings settings, DataSource dataSource) {
        this.settings = settings;
        this.dataSource = dataSource;
    }

    @Override
    public void afterPropertiesSet() throws SQLException {
        if (!settings.devLoginEnabled()) {
            return;
        }
        String url;
        try (Connection c = dataSource.getConnection()) {
            url = c.getMetaData().getURL();
        }
        if (!isLocalDatabase(url)) {
            throw new IllegalStateException("Dev login (app.auth.dev-login-enabled / the 'dev' profile) is on, "
                    + "but the database is not local: " + hostOf(url) + ". It would let anyone become admin. "
                    + "Turn dev login off for this deployment.");
        }
        log.warn("Dev login is ON (POST /api/v1/auth/dev). Local database only; never in production.");
    }

    /** True for jdbc URLs whose every host is this machine. Unknown or unparsable URLs are not local. */
    static boolean isLocalDatabase(String jdbcUrl) {
        String hosts = hostOf(jdbcUrl);
        if (hosts == null || hosts.isEmpty()) {
            return false;
        }
        for (String hostAndPort : hosts.split(",")) {
            if (!LOCAL_HOSTS.contains(stripPort(hostAndPort.strip().toLowerCase(Locale.ROOT)))) {
                return false;
            }
        }
        return true;
    }

    /** The host[:port] list of a jdbc URL like {@code jdbc:postgresql://host:5432/db?x=y}, or null. */
    static String hostOf(String jdbcUrl) {
        if (jdbcUrl == null) {
            return null;
        }
        int start = jdbcUrl.indexOf("//");
        if (start < 0) {
            return null;
        }
        String rest = jdbcUrl.substring(start + 2);
        int end = rest.length();
        for (char stop : new char[] {'/', '?'}) {
            int i = rest.indexOf(stop);
            if (i >= 0 && i < end) {
                end = i;
            }
        }
        String hosts = rest.substring(0, end);
        int at = hosts.lastIndexOf('@'); // user:password@host
        return at >= 0 ? hosts.substring(at + 1) : hosts;
    }

    private static String stripPort(String hostAndPort) {
        if (hostAndPort.startsWith("[")) { // [::1]:5432
            int close = hostAndPort.indexOf(']');
            return close > 0 ? hostAndPort.substring(0, close + 1) : hostAndPort;
        }
        int colon = hostAndPort.indexOf(':');
        boolean ipv6 = colon >= 0 && hostAndPort.indexOf(':', colon + 1) >= 0;
        return colon < 0 || ipv6 ? hostAndPort : hostAndPort.substring(0, colon);
    }
}
