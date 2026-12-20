package ru.campus.portal.repository;

import java.util.Optional;

public interface AccountRepository {
    Optional<AccountData> findByUsername(String username);

    record AccountData(long id, String username, String passwordHash, String role, long personId,
                       String fullName, String groupName, boolean enabled, long sessionVersion) {
        @Override public String toString() { return "AccountData[id=" + id + "]"; }
    }
}
