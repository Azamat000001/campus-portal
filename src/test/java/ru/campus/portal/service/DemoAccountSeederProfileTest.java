package ru.campus.portal.service;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class DemoAccountSeederProfileTest {
    @ParameterizedTest
    @CsvSource({
        "'', false",
        "demo, true",
        "prod, false",
        "staging, false",
        "'demo,prod', false",
        "'demo,staging', false"
    })
    void registersSeederOnlyForIsolatedDemo(String profiles, boolean expected) {
        try (var context = new AnnotationConfigApplicationContext()) {
            if (!profiles.isEmpty()) {
                context.getEnvironment().setActiveProfiles(profiles.split(","));
            }
            context.registerBean(JdbcTemplate.class, () -> mock(JdbcTemplate.class));
            context.registerBean(PasswordEncoder.class, () -> mock(PasswordEncoder.class));
            context.register(DemoAccountSeeder.class, MigrationGuard.class);
            context.refresh();
            assertEquals(expected ? 0 : 1, context.getBeansOfType(MigrationGuard.class).size());

            assertEquals(expected ? 1 : 0, context.getBeansOfType(DemoAccountSeeder.class).size());
        }
    }
}
