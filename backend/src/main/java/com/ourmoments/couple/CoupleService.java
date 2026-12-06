package com.ourmoments.couple;

import com.ourmoments.anniversary.AnniversaryCalculator;
import com.ourmoments.auth.Names;
import com.ourmoments.auth.UserAccount;
import com.ourmoments.auth.UserAccountRepository;
import com.ourmoments.common.error.ApiException;
import com.ourmoments.common.security.CurrentUser;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CoupleService {

    private final CoupleRepository couples;
    private final CoupleMemberRepository members;
    private final UserAccountRepository users;
    private final Clock clock;

    public CoupleService(
            CoupleRepository couples,
            CoupleMemberRepository members,
            UserAccountRepository users,
            Clock clock) {
        this.couples = couples;
        this.members = members;
        this.users = users;
        this.clock = clock;
    }

    @Transactional
    public CoupleResponse create(CurrentUser current, CreateCoupleRequest request) {
        UUID userId = current.require().getId();
        if (members.existsByUserId(userId)) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_IN_COUPLE", "이미 커플에 속해 있습니다.");
        }
        UserAccount user = users.findById(userId).orElseThrow();
        String nickname = request.nickname() == null || request.nickname().isBlank()
                ? user.getDisplayName()
                : Names.nickname(request.nickname());
        Couple couple = couples.save(Couple.create(Names.optionalCoupleName(request.displayName()), request.relationshipStartedOn()));
        members.save(new CoupleMember(couple.getId(), userId, nickname));
        return toResponse(couple);
    }

    @Transactional(readOnly = true)
    public CoupleResponse current(CurrentUser current) {
        return toResponse(requireCouple(current));
    }

    @Transactional
    public CoupleResponse update(CurrentUser current, UpdateCoupleRequest request) {
        Couple couple = requireCouple(current);
        if (request.displayName() != null) {
            couple.setDisplayName(Names.optionalCoupleName(request.displayName()));
        }
        if (request.relationshipStartedOn() != null || Boolean.TRUE.equals(request.clearRelationshipStartedOn())) {
            couple.setRelationshipStartedOn(
                    Boolean.TRUE.equals(request.clearRelationshipStartedOn()) ? null : request.relationshipStartedOn());
        }
        return toResponse(couple);
    }

    @Transactional
    public void updateNickname(CurrentUser current, String nickname) {
        CoupleMember member = members.findByUserId(current.require().getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NO_COUPLE", "커플 정보가 없습니다."));
        member.setNickname(Names.nickname(nickname));
    }

    @Transactional
    public void updateDisplayName(CurrentUser current, String displayName) {
        UserAccount user = users.findById(current.require().getId()).orElseThrow();
        user.setDisplayName(Names.displayName(displayName));
    }

    public Couple requireCouple(CurrentUser current) {
        CoupleMember member = members.findByUserId(current.require().getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NO_COUPLE", "커플 정보가 없습니다."));
        return couples.findById(member.getCoupleId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "커플을 찾을 수 없습니다."));
    }

    public LocalDate today(Couple couple) {
        ZoneId zone;
        try {
            zone = ZoneId.of(couple.getTimezone());
        } catch (DateTimeException exception) {
            zone = ZoneId.of("Asia/Seoul");
        }
        return LocalDate.now(clock.withZone(zone));
    }

    public CoupleResponse toResponse(Couple couple) {
        LocalDate today = today(couple);
        List<MemberResponse> memberResponses = members.findByCoupleId(couple.getId()).stream()
                .map(member -> {
                    UserAccount user = users.findById(member.getUserId()).orElseThrow();
                    return new MemberResponse(user.getId(), member.getNickname(), user.getDisplayName());
                })
                .toList();
        return new CoupleResponse(
                couple.getId(),
                couple.getDisplayName(),
                couple.getRelationshipStartedOn(),
                AnniversaryCalculator.daysTogether(couple.getRelationshipStartedOn(), today),
                AnniversaryCalculator.daysUntilStart(couple.getRelationshipStartedOn(), today),
                couple.getTimezone(),
                null,
                null,
                couple.getProfileImagePath() != null,
                memberResponses);
    }

    public record CreateCoupleRequest(String displayName, LocalDate relationshipStartedOn, String nickname) {
    }

    public record UpdateCoupleRequest(String displayName, LocalDate relationshipStartedOn, Boolean clearRelationshipStartedOn) {
    }

    public record MemberResponse(UUID userId, String nickname, String displayName) {
    }

    public record CoupleResponse(
            UUID id,
            String displayName,
            LocalDate relationshipStartedOn,
            Integer daysTogether,
            Integer daysUntilStart,
            String timezone,
            Integer placeGroupRadiusMeters,
            Object home,
            boolean hasProfileImage,
            List<MemberResponse> members) {
    }
}
