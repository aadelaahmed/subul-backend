package app.subul.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * application.yml must parse. A default value with ": " in it (Arabic reminder text, say) has to be
 * quoted, or YAML reads it as a new key and every integration test fails to start, far from the cause.
 */
class ApplicationYmlTest {

    @Test
    @SuppressWarnings("unchecked")
    void parses() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/application.yml")) {
            Map<String, Object> yml = new Yaml().load(in);
            Map<String, Object> reminders = (Map<String, Object>) ((Map<String, Object>) yml.get("app")).get("reminders");
            assertThat(reminders).containsKeys("daily", "suggest", "daily-lengths");
        }
    }
}
