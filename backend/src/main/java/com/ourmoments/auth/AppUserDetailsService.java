package com.ourmoments.auth;

import com.ourmoments.common.security.AppUserDetails;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class AppUserDetailsService implements UserDetailsService {

    private final UserAccountRepository users;

    public AppUserDetailsService(UserAccountRepository users) {
        this.users = users;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        UserAccount user = users.findByLoginId(username)
                .orElseThrow(() -> new UsernameNotFoundException("user"));
        return new AppUserDetails(
                user.getId(),
                user.getLoginId(),
                user.getPasswordHash(),
                user.getStatus() == UserStatus.ACTIVE);
    }
}
