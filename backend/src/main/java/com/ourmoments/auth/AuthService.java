package com.ourmoments.auth;

import com.ourmoments.common.error.ApiException;
import com.ourmoments.common.security.AppUserDetails;
import com.ourmoments.common.security.CurrentUser;
import com.ourmoments.couple.Couple;
import com.ourmoments.couple.CoupleInvitation;
import com.ourmoments.couple.CoupleInvitationRepository;
import com.ourmoments.couple.CoupleMember;
import com.ourmoments.couple.CoupleMemberRepository;
import com.ourmoments.couple.CoupleRepository;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserAccountRepository users;
    private final CoupleRepository couples;
    private final CoupleMemberRepository members;
    private final CoupleInvitationRepository invitations;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final LoginAttemptGuard loginAttempts;
    private final EntityManager entityManager;
    private final FindByIndexNameSessionRepository<? extends Session> sessions;
    private final Duration invitationTtl;
    private final SecureRandom random = new SecureRandom();

    public AuthService(
            UserAccountRepository users,
            CoupleRepository couples,
            CoupleMemberRepository members,
            CoupleInvitationRepository invitations,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            LoginAttemptGuard loginAttempts,
            EntityManager entityManager,
            FindByIndexNameSessionRepository<? extends Session> sessions,
            @Value("${app.invitation-ttl:168h}") Duration invitationTtl) {
        this.users = users;
        this.couples = couples;
        this.members = members;
        this.invitations = invitations;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.loginAttempts = loginAttempts;
        this.entityManager = entityManager;
        this.sessions = sessions;
        this.invitationTtl = invitationTtl;
    }

    public boolean inviteRequired() {
        return users.count() > 0;
    }

    @Transactional
    public UserAccount signup(SignupRequest request) {
        entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(230623)").getSingleResult();
        String loginId = LoginIds.normalize(request.loginId());
        Passwords.check(request.password());
        String displayName = Names.displayName(request.displayName());
        if (users.existsByLoginId(loginId)) {
            throw new ApiException(HttpStatus.CONFLICT, "LOGIN_ID_TAKEN", "이미 사용 중인 아이디입니다.");
        }
        Couple joined = null;
        if (users.count() == 0) {
            if (request.invitationCode() != null && !request.invitationCode().isBlank()) {
                throw ApiException.validation("invitationCode", "첫 계정은 초대 코드 없이 만듭니다.");
            }
        } else {
            joined = consumeInvitation(request.invitationCode());
        }
        UserAccount user = users.save(UserAccount.create(loginId, passwordEncoder.encode(request.password()), displayName));
        if (joined != null) {
            String nickname = request.nickname() == null || request.nickname().isBlank()
                    ? displayName
                    : Names.nickname(request.nickname());
            members.save(new CoupleMember(joined.getId(), user.getId(), nickname));
        }
        return user;
    }

    public void authenticate(String loginId, String password) {
        String normalized = LoginIds.normalize(loginId);
        loginAttempts.check(normalized);
        try {
            var authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(normalized, password));
            SecurityContextHolder.getContext().setAuthentication(authentication);
            loginAttempts.success(normalized);
        } catch (AuthenticationException exception) {
            loginAttempts.failure(normalized);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "아이디 또는 비밀번호가 올바르지 않습니다.");
        }
    }

    @Transactional
    public IssuedInvitation invite(CurrentUser current) {
        AppUserDetails user = current.require();
        CoupleMember member = members.findByUserId(user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NO_COUPLE", "커플 정보가 없습니다."));
        if (members.countByCoupleId(member.getCoupleId()) >= 2) {
            throw new ApiException(HttpStatus.CONFLICT, "COUPLE_FULL", "이미 두 사람이 연결된 커플입니다.");
        }
        byte[] bytes = new byte[16];
        random.nextBytes(bytes);
        String code = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expiresAt = Instant.now().plus(invitationTtl);
        CoupleInvitation invitation = invitations.save(
                CoupleInvitation.issue(member.getCoupleId(), sha256(code), expiresAt, user.getId()));
        return new IssuedInvitation(invitation.getId(), code, expiresAt);
    }

    @Transactional
    public void revokeInvitation(CurrentUser current, java.util.UUID invitationId) {
        CoupleMember member = requireMember(current);
        CoupleInvitation invitation = invitations.findByIdAndCoupleId(invitationId, member.getCoupleId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "초대를 찾을 수 없습니다."));
        invitation.setRevokedAt(Instant.now());
    }

    @Transactional
    public void changePassword(CurrentUser current, String currentPassword, String newPassword, String sessionId) {
        AppUserDetails principal = current.require();
        Passwords.check(newPassword);
        UserAccount user = users.findById(principal.getId()).orElseThrow();
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "현재 비밀번호가 올바르지 않습니다.");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        sessions.findByPrincipalName(user.getLoginId()).keySet().stream()
                .filter(id -> !id.equals(sessionId))
                .forEach(sessions::deleteById);
    }

    public Optional<CoupleMember> membership(java.util.UUID userId) {
        return members.findByUserId(userId);
    }

    public UserAccount requireAccount(java.util.UUID userId) {
        return users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "로그인이 필요합니다."));
    }

    private CoupleMember requireMember(CurrentUser current) {
        return members.findByUserId(current.require().getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NO_COUPLE", "커플 정보가 없습니다."));
    }

    private Couple consumeInvitation(String rawCode) {
        if (rawCode == null || rawCode.isBlank()) {
            throw ApiException.validation("invitationCode", "초대 코드를 입력해 주세요.");
        }
        CoupleInvitation invitation = invitations.findByCodeHashForUpdate(sha256(rawCode.trim()))
                .orElseThrow(this::invalidInvitation);
        if (invitation.getRevokedAt() != null
                || invitation.getExpiresAt().isBefore(Instant.now())
                || invitation.getUseCount() >= invitation.getMaxUses()) {
            throw invalidInvitation();
        }
        if (members.countByCoupleId(invitation.getCoupleId()) >= 2) {
            throw new ApiException(HttpStatus.CONFLICT, "COUPLE_FULL", "이미 두 사람이 연결된 커플입니다.");
        }
        invitation.setUseCount(invitation.getUseCount() + 1);
        return couples.findById(invitation.getCoupleId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "커플을 찾을 수 없습니다."));
    }

    private ApiException invalidInvitation() {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVITATION_INVALID", "초대 코드가 유효하지 않습니다.");
    }

    static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    public record IssuedInvitation(java.util.UUID id, String code, Instant expiresAt) {
    }
}
