package ru.campus.portal.service;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProductionDatabaseGuardTest {
    @Test void failClosed() {
        var db = mock(JdbcTemplate.class);
        assertThrows(IllegalStateException.class, () -> new ProductionDatabaseGuard(db, " "));
        verifyNoInteractions(db);
        when(db.queryForObject(ProductionDatabaseGuard.SAFE_RUNTIME, Boolean.class, "migrator"))
                .thenReturn(false).thenReturn(null).thenReturn(true);
        assertThrows(IllegalStateException.class, () -> new ProductionDatabaseGuard(db, "migrator"));
        assertThrows(IllegalStateException.class, () -> new ProductionDatabaseGuard(db, "migrator"));
        assertDoesNotThrow(() -> new ProductionDatabaseGuard(db, "migrator"));
    }
}
