package ru.campus.portal.model;

import java.util.Collection;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public record PortalUserDetails(long id, String username, String password, String role, long personId,
                                String fullName, String groupName, boolean enabled, long sessionVersion) implements UserDetails {
    public PortalUserDetails(long id, String username, String password, String role, long personId,
                             String fullName, String groupName, boolean enabled) {
        this(id, username, password, role, personId, fullName, groupName, enabled, 0);
    }
    @Override public String getUsername() { return username; }
    @Override public String getPassword() { return password; }
    @Override public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role));
    }
    @Override public boolean isAccountNonExpired() { return true; }
    @Override public boolean isAccountNonLocked() { return true; }
    @Override public boolean isCredentialsNonExpired() { return true; }
    @Override public boolean isEnabled() { return enabled; }
    @Override public String toString() { return "PortalUserDetails[id=" + id + ", role=" + role + "]"; }
}
