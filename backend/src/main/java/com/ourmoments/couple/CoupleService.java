package com.ourmoments.couple;

import com.ourmoments.anniversary.AnniversaryCalculator;
import com.ourmoments.auth.Names;
import com.ourmoments.auth.UserAccount;
import com.ourmoments.auth.UserAccountRepository;
import com.ourmoments.common.error.ApiException;
import com.ourmoments.common.security.CurrentUser;
import com.ourmoments.place.Geo;
import java.math.BigDecimal;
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
        if (Boolean.TRUE.equals(request.clearPlaceGroupRadius())) {
            couple.setPlaceGroupRadiusM(null);
        } else if (request.placeGroupRadiusMeters() != null) {
            int radius = request.placeGroupRadiusMeters();
            if (radius < 10 || radius > 5000) {
                throw ApiException.validation("placeGroupRadiusMeters", "반경은 10m 이상 5000m 이하여야 합니다.");
            }
            couple.setPlaceGroupRadiusM(radius);
        }
        if (Boolean.TRUE.equals(request.clearHome())) {
            couple.setHomeLatitude(null);
            couple.setHomeLongitude(null);
            couple.setHomeLabel(null);
        } else if (request.homeLatitude() != null || request.homeLongitude() != null) {
            if (!Geo.valid(request.homeLatitude(), request.homeLongitude())) {
                throw ApiException.validation("homeLatitude", "기준 위치의 위도와 경도를 함께 입력해 주세요.");
            }
            couple.setHomeLatitude(Geo.coordinate(request.homeLatitude()));
            couple.setHomeLongitude(Geo.coordinate(request.homeLongitude()));
            if (request.homeLabel() != null) {
                couple.setHomeLabel(label(request.homeLabel()));
            }
        } else if (request.homeLabel() != null) {
            couple.setHomeLabel(label(request.homeLabel()));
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
                couple.getPlaceGroupRadiusM(),
                home(couple),
                couple.getProfileImagePath() != null,
                memberResponses);
    }

    public record CreateCoupleRequest(String displayName, LocalDate relationshipStartedOn, String nickname) {
    }

    public record UpdateCoupleRequest(
            String displayName,
            LocalDate relationshipStartedOn,
            Boolean clearRelationshipStartedOn,
            Integer placeGroupRadiusMeters,
            Boolean clearPlaceGroupRadius,
            BigDecimal homeLatitude,
            BigDecimal homeLongitude,
            String homeLabel,
            Boolean clearHome) {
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
            Home home,
            boolean hasProfileImage,
            List<MemberResponse> members) {
    }

    public record Home(BigDecimal latitude, BigDecimal longitude, String label) {
    }

    private static Home home(Couple couple) {
        if (couple.getHomeLatitude() == null || couple.getHomeLongitude() == null) {
            return null;
        }
        return new Home(couple.getHomeLatitude(), couple.getHomeLongitude(), couple.getHomeLabel());
    }

    private static String label(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > 80) {
            throw ApiException.validation("homeLabel", "기준 위치 이름은 80자 이하여야 합니다.");
        }
        return trimmed;
    }
}
