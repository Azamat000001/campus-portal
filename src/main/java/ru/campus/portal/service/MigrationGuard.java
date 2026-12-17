package ru.campus.portal.service;

import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile("!demo | prod | production | staging")
public class MigrationGuard {
    @Bean
    FlywayMigrationStrategy migrateCleanSchema() {
        return flyway -> {
            var config = flyway.getConfiguration();
            var locations = config.getLocations();
            if (locations.length != 1 || !"classpath:db/clean".equals(locations[0].getDescriptor())
                    || config.isBaselineOnMigrate() || !config.isValidateOnMigrate()
                    || !config.isCleanDisabled()) {
                throw new IllegalStateException("Unsafe Flyway configuration for a non-demo environment");
            }
            // Reject a legacy baseline marker even if it has no checksum to compare.
            for (var migration : flyway.info().applied()) {
                if (migration.getType().isBaseline()) {
                    throw new IllegalStateException("Manual baseline requires a reviewed data import");
                }
            }
            flyway.migrate();
            flyway.validate();
        };
    }
}
