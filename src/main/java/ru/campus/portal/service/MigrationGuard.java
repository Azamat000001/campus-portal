package ru.campus.portal.service;

import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile("!demo | prod | production | staging")
public class MigrationGuard {
    // Legacy V1/V2 write synthetic grades and enrollments. Never run them on live data.
    @Bean
    FlywayMigrationStrategy validateOnly() {
        return flyway -> {
            flyway.validate();
            if (flyway.info().current() == null || flyway.info().pending().length != 0) {
                throw new IllegalStateException("Non-demo environments require a reviewed, migrated schema");
            }
        };
    }
}
