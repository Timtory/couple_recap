package com.ourmoments.auth;

import com.ourmoments.common.security.AppUserDetails;
import com.ourmoments.common.security.CurrentUser;
import com.ourmoments.couple.CoupleMember;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class AuthController {

    private final AuthService authService;
    private final AppUserDetailsService userDetailsService;
    private final CurrentUser currentUser;
    private final com.ourmoments.couple.CoupleService coupleService;

    public AuthController(
            AuthService authService,
            AppUserDetailsService userDetailsService,
            CurrentUser currentUser,
            com.ourmoments.couple.CoupleService coupleService) {
        this.authService = authService;
        this.userDetailsService = userDetailsService;
        this.currentUser = currentUser;
        this.coupleService = coupleService;
    }

    @GetMapping("/auth/registration")
    public Map<String, Boolean> registration() {
        return Map.of("inviteRequired", authService.inviteRequired());
    }

    @GetMapping("/auth/csrf")
    public Map<String, String> csrf(CsrfToken csrfToken) {
        return Map.of("token", csrfToken.getToken(), "headerName", csrfToken.getHeaderName());
    }

    @PostMapping("/auth/signup")
    public ResponseEntity<MeResponse> signup(@RequestBody SignupRequest request, HttpServletRequest http, CsrfToken csrfToken) {
        UserAccount user = authService.signup(request);
        establish(user.getLoginId(), http);
        return ResponseEntity.status(HttpStatus.CREATED).body(me(csrfToken));
    }

    @PostMapping("/auth/login")
    public MeResponse login(@RequestBody LoginRequest request, HttpServletRequest http, CsrfToken csrfToken) {
        authService.authenticate(request.loginId(), request.password());
        http.getSession(true);
        return me(csrfToken);
    }

    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/auth/me")
    public MeResponse me(CsrfToken csrfToken) {
        AppUserDetails principal = currentUser.require();
        UserAccount user = authService.requireAccount(principal.getId());
        CoupleMember membership = authService.membership(user.getId()).orElse(null);
        return new MeResponse(
                user.getId(),
                user.getLoginId(),
                user.getDisplayName(),
                membership == null ? null : membership.getNickname(),
                membership == null ? null : membership.getCoupleId(),
                csrfToken.getToken());
    }

    @PatchMapping("/users/me")
    public MeResponse updateMe(@RequestBody ProfileUpdateRequest request, CsrfToken csrfToken) {
        if (request.displayName() != null) {
            coupleService.updateDisplayName(currentUser, request.displayName());
        }
        if (request.nickname() != null) {
            coupleService.updateNickname(currentUser, request.nickname());
        }
        return me(csrfToken);
    }

    @PutMapping("/users/me/password")
    public ResponseEntity<Void> changePassword(@RequestBody PasswordChangeRequest request, HttpServletRequest http) {
        HttpSession session = http.getSession(false);
        authService.changePassword(
                currentUser,
                request.currentPassword(),
                request.newPassword(),
                session == null ? "" : session.getId());
        return ResponseEntity.noContent().build();
    }

    private void establish(String loginId, HttpServletRequest request) {
        AppUserDetails details = (AppUserDetails) userDetailsService.loadUserByUsername(loginId);
        var authentication = UsernamePasswordAuthenticationToken.authenticated(details, null, details.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(authentication);
        request.getSession(true);
    }
}
