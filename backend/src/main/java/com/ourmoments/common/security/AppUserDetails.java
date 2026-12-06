package com.ourmoments.common.security;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public class AppUserDetails implements UserDetails {

    private final UUID id;
    private final String loginId;
    private final String passwordHash;
    private final boolean enabled;

    public AppUserDetails(UUID id, String loginId, String passwordHash, boolean enabled) {
        this.id = id;
        this.loginId = loginId;
        this.passwordHash = passwordHash;
        this.enabled = enabled;
    }

    public UUID getId() {
        return id;
    }

    @Override
    public String getUsername() {
        return loginId;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of();
    }
}
