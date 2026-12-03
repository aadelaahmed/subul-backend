package app.subul;

import java.io.IOException;

import javax.sql.DataSource;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * A real PostgreSQL for integration tests, in one of two ways:
 * <ul>
 *   <li>Docker (CI, and any machine with Docker running): PostgreSQL 17 via Testcontainers.</li>
 *   <li>Embedded: PostgreSQL binaries started inside the test run, for machines without Docker.</li>
 * </ul>
 * Chosen automatically: Docker when it answers, embedded otherwise. Force one with the property
 * {@code subul.test.db=docker|embedded} (or the environment variable {@code SUBUL_TEST_DB}).
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfig {

    @Bean
    @ServiceConnection
    @Conditional(UseDocker.class)
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:17");
    }

    @Bean(destroyMethod = "close")
    @Conditional(UseEmbedded.class)
    EmbeddedPostgres embeddedPostgres() throws IOException {
        return EmbeddedPostgres.builder().start();
    }

    @Bean
    @Conditional(UseEmbedded.class)
    DataSource dataSource(EmbeddedPostgres postgres) {
        return postgres.getPostgresDatabase();
    }

    /** "docker" or "embedded": the forced choice, else Docker if it is reachable. */
    static String mode(ConditionContext context) {
        String forced = context.getEnvironment().getProperty("subul.test.db");
        if (forced != null && !forced.isBlank()) {
            return forced.strip().toLowerCase();
        }
        return DockerCheck.AVAILABLE ? "docker" : "embedded";
    }

    static class UseDocker implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return "docker".equals(mode(context));
        }
    }

    static class UseEmbedded implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return "embedded".equals(mode(context));
        }
    }

    /** Asked once per test run: probing Docker takes a moment. */
    private static final class DockerCheck {
        static final boolean AVAILABLE = probe();

        private static boolean probe() {
            try {
                return DockerClientFactory.instance().isDockerAvailable();
            } catch (Throwable e) {
                return false;
            }
        }
    }
}
