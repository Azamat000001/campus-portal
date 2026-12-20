package ru.campus.portal.service;

import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.repository.AccountRepository;

@Service
public class AccountService implements UserDetailsService {
    private final AccountRepository accounts;

    public AccountService(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    public PortalUserDetails loadUserByUsername(String username) {
        var account = accounts.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("Аккаунт не найден"));
        return new PortalUserDetails(account.id(), account.username(), account.passwordHash(), account.role(),
                account.personId(), account.fullName(), account.groupName(), account.enabled(), account.sessionVersion());
    }
}
