package app.subul;

import org.springframework.boot.SpringApplication;

/**
 * Runs the real app locally with a throw-away PostgreSQL (Docker if running, embedded otherwise), so a
 * developer needs no database installed:
 * <pre>
 *   SPRING_PROFILES_ACTIVE=dev mvn spring-boot:test-run
 * </pre>
 * Data lives only while the app runs. For a database that keeps its data, use compose.yaml instead.
 */
public class TestSubulApplication {

    public static void main(String[] args) {
        SpringApplication.from(SubulApplication::main).with(TestcontainersConfig.class).run(args);
    }
}
