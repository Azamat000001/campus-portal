package ru.campus.portal.service;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class RenderDemoSeederTest {
    private final JdbcTemplate db = mock(JdbcTemplate.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);

    @Test void rejectsOtherDatabasesBeforeWriting() {
        when(db.queryForObject("SELECT current_database()", String.class)).thenReturn("other_database");
        var seeder = new RenderDemoSeeder(db, encoder, "", "", "");
        assertThrows(IllegalStateException.class, () -> seeder.run(null));
        verify(db, never()).execute(anyString());
        verifyNoInteractions(encoder);
    }

    @Test void rejectsMissingSecretsBeforeInserting() {
        when(db.queryForObject("SELECT current_database()", String.class)).thenReturn("campus_portal_cloud_demo");
        when(db.queryForObject(anyString(), eq(Integer.class))).thenReturn(0);
        var seeder = new RenderDemoSeeder(db, encoder, "", "", "");
        assertThrows(IllegalStateException.class, () -> seeder.run(null));
        verify(db, never()).update(anyString());
        verifyNoInteractions(encoder);
    }

    @Test void refusesUnrecognizedExistingAccounts() {
        when(db.queryForObject("SELECT current_database()", String.class)).thenReturn("campus_portal_cloud_demo");
        when(db.queryForObject(anyString(), eq(Integer.class))).thenReturn(1);
        var seeder = new RenderDemoSeeder(db, encoder, "", "", "");
        assertThrows(IllegalStateException.class, () -> seeder.run(null));
        verifyNoInteractions(encoder);
    }
}
