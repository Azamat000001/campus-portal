package ru.campus.portal.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import ru.campus.portal.repository.AccountRepository;
import ru.campus.portal.repository.AccountRepository.AccountData;

class AccountServiceTest {
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final AccountService service = new AccountService(accounts);
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder(4);

    private AccountData account(String role, boolean enabled) {
        return new AccountData(1, "alice", passwords.encode("test-password"), role, 7, "Alice", "G", enabled, 3);
    }

    @Test void mapsAllFieldsIncludingDisabledStatusAndSessionVersion() {
        var data = account("STUDENT", false);
        when(accounts.findByUsername("alice")).thenReturn(Optional.of(data));
        var user = service.loadUserByUsername("alice");
        assertEquals(data.passwordHash(), user.password());
        assertEquals("STUDENT", user.role());
        assertEquals(7, user.personId());
        assertEquals("G", user.groupName());
        assertFalse(user.enabled());
        assertEquals(3, user.sessionVersion());
    }

    @Test void missingAccountRaisesTheExistingException() {
        when(accounts.findByUsername("missing")).thenReturn(Optional.empty());
        assertThrows(UsernameNotFoundException.class, () -> service.loadUserByUsername("missing"));
    }

    @Test void bcryptAuthenticationPreservesRolesAndRejectsInvalidCredentials() {
        var provider = new DaoAuthenticationProvider(service);
        provider.setPasswordEncoder(passwords);
        for (String role : new String[]{"STUDENT", "TEACHER", "ADMIN"}) {
            when(accounts.findByUsername("alice")).thenReturn(Optional.of(account(role, true)));
            var auth = provider.authenticate(UsernamePasswordAuthenticationToken.unauthenticated("alice", "test-password"));
            assertTrue(auth.isAuthenticated());
            assertEquals("ROLE_" + role, auth.getAuthorities().iterator().next().getAuthority());
        }
        assertThrows(BadCredentialsException.class, () -> provider.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("alice", "wrong")));
        when(accounts.findByUsername("missing")).thenReturn(Optional.empty());
        assertThrows(BadCredentialsException.class, () -> provider.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("missing", "wrong")));
        when(accounts.findByUsername("alice")).thenReturn(Optional.of(account("STUDENT", false)));
        assertThrows(DisabledException.class, () -> provider.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("alice", "test-password")));
    }
}
