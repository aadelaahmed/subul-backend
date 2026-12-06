package app.subul.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import app.subul.application.catalog.ClipLengthSettings;
import app.subul.domain.catalog.ClipLengths;

/**
 * Makes Spring beans of domain rules. The domain stays plain Java (no annotations); this is where it meets the
 * container, with the values from the settings.
 */
@Configuration(proxyBeanMethods = false)
class CatalogBeans {

    @Bean
    ClipLengths clipLengths(ClipLengthSettings settings) {
        return new ClipLengths(settings.bands());
    }
}
