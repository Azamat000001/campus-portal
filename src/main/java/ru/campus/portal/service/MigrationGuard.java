package ru.campus.portal.service;

import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import java.sql.SQLException;

@Configuration(proxyBeanMethods = false)
@Profile("!demo | prod | production | staging")
public class MigrationGuard {
    @Bean
    FlywayMigrationStrategy migrateCleanSchema(Environment environment) {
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
            if (environment.matchesProfiles("render-demo")) {
                if (!environment.matchesProfiles("prod") || environment.matchesProfiles("demo")) {
                    throw new IllegalStateException("Render demo requires the production security profile");
                }
                try (var connection = config.getDataSource().getConnection();
                     var statement = connection.createStatement();
                     var result = statement.executeQuery("SELECT current_database()")) {
                    if (!result.next() || !"campus_portal_cloud_demo".equals(result.getString(1))) {
                        throw new IllegalStateException("Render demo requires its dedicated database");
                    }
                } catch (SQLException e) {
                    throw new IllegalStateException("Cannot verify the Render demo database", e);
                }
            }
            flyway.migrate();
            flyway.validate();
        };
    }
}
