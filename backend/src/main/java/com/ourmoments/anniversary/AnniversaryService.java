package com.ourmoments.anniversary;

import com.ourmoments.common.error.ApiException;
import com.ourmoments.common.security.CurrentUser;
import com.ourmoments.couple.Couple;
import com.ourmoments.couple.CoupleMemberRepository;
import com.ourmoments.couple.CoupleService;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnniversaryService {

    private final AnniversaryRepository anniversaries;
    private final CoupleService couples;
    private final CoupleMemberRepository members;

    public AnniversaryService(
            AnniversaryRepository anniversaries,
            CoupleService couples,
            CoupleMemberRepository members) {
        this.anniversaries = anniversaries;
        this.couples = couples;
        this.members = members;
    }

    @Transactional(readOnly = true)
    public List<AnniversaryResponse> list(CurrentUser current) {
        Couple couple = couples.requireCouple(current);
        return anniversaries.findByCoupleIdOrderByCreatedAtAsc(couple.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<UpcomingResponse> upcoming(CurrentUser current, int limit) {
        int bounded = Math.min(Math.max(limit, 1), 20);
        Couple couple = couples.requireCouple(current);
        LocalDate today = couples.today(couple);
        List<AnniversaryCalculator.Rule> rules = anniversaries.findByCoupleIdOrderByCreatedAtAsc(couple.getId()).stream()
                .map(anniversary -> new AnniversaryCalculator.Rule(
                        anniversary.getId(),
                        anniversary.getKind(),
                        anniversary.getTitle(),
                        anniversary.getRecurrence(),
                        anniversary.getMonth(),
                        anniversary.getDay(),
                        anniversary.getOccursOn()))
                .toList();
        return AnniversaryCalculator.upcoming(couple.getRelationshipStartedOn(), today, rules, bounded).stream()
                .map(item -> new UpcomingResponse(
                        item.source(), item.kind(), item.title(), item.occursOn(), item.daysUntil(), item.id()))
                .toList();
    }

    @Transactional
    public AnniversaryResponse create(CurrentUser current, AnniversaryRequest request) {
        Couple couple = couples.requireCouple(current);
        Normalized normalized = normalize(request, couple.getId());
        Anniversary anniversary = anniversaries.save(Anniversary.create(
                couple.getId(),
                normalized.kind(),
                normalized.title(),
                normalized.recurrence(),
                normalized.month(),
                normalized.day(),
                normalized.occursOn(),
                normalized.subjectUserId()));
        return toResponse(anniversary);
    }

    @Transactional
    public AnniversaryResponse update(CurrentUser current, UUID id, AnniversaryRequest request) {
        Couple couple = couples.requireCouple(current);
        Anniversary anniversary = anniversaries.findByIdAndCoupleId(id, couple.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "기념일을 찾을 수 없습니다."));
        Normalized normalized = normalize(request, couple.getId());
        anniversary.setKind(normalized.kind());
        anniversary.setTitle(normalized.title());
        anniversary.setRecurrence(normalized.recurrence());
        anniversary.setMonth(normalized.month());
        anniversary.setDay(normalized.day());
        anniversary.setOccursOn(normalized.occursOn());
        anniversary.setSubjectUserId(normalized.subjectUserId());
        return toResponse(anniversary);
    }

    @Transactional
    public void delete(CurrentUser current, UUID id) {
        Couple couple = couples.requireCouple(current);
        Anniversary anniversary = anniversaries.findByIdAndCoupleId(id, couple.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "기념일을 찾을 수 없습니다."));
        anniversaries.delete(anniversary);
    }

    private Normalized normalize(AnniversaryRequest request, UUID coupleId) {
        if (request == null || request.title() == null || request.title().isBlank()) {
            throw ApiException.validation("title", "이름을 입력해 주세요.");
        }
        String title = request.title().trim();
        if (title.length() > 40) {
            throw ApiException.validation("title", "이름은 40자 이하여야 합니다.");
        }
        String kind = request.kind();
        String recurrence = request.recurrence();
        if (!"BIRTHDAY".equals(kind) && !"CUSTOM".equals(kind)) {
            throw ApiException.validation("kind", "생일 또는 직접 입력만 등록할 수 있습니다.");
        }
        if (!"YEARLY".equals(recurrence) && !"ONCE".equals(recurrence)) {
            throw ApiException.validation("recurrence", "반복 방식이 올바르지 않습니다.");
        }
        if ("BIRTHDAY".equals(kind) && !"YEARLY".equals(recurrence)) {
            throw ApiException.validation("recurrence", "생일은 매년 반복입니다.");
        }
        Integer month = null;
        Integer day = null;
        LocalDate occursOn = null;
        if ("YEARLY".equals(recurrence)) {
            if (request.month() == null || request.day() == null) {
                throw ApiException.validation("month", "월과 일을 입력해 주세요.");
            }
            if (!validMonthDay(request.month(), request.day())) {
                throw ApiException.validation("day", "없는 날짜입니다.");
            }
            month = request.month();
            day = request.day();
        } else {
            if (request.occursOn() == null) {
                throw ApiException.validation("occursOn", "날짜를 입력해 주세요.");
            }
            occursOn = request.occursOn();
        }
        if (request.subjectUserId() != null && members.findByCoupleId(coupleId).stream()
                .noneMatch(member -> member.getUserId().equals(request.subjectUserId()))) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "구성원을 찾을 수 없습니다.");
        }
        return new Normalized(kind, title, recurrence, month, day, occursOn, request.subjectUserId());
    }

    private static boolean validMonthDay(int month, int day) {
        if (month == 2 && day == 29) {
            return true;
        }
        try {
            YearMonth.of(2026, month).atDay(day);
            return true;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private AnniversaryResponse toResponse(Anniversary anniversary) {
        return new AnniversaryResponse(
                anniversary.getId(),
                anniversary.getKind(),
                anniversary.getTitle(),
                anniversary.getRecurrence(),
                anniversary.getMonth(),
                anniversary.getDay(),
                anniversary.getOccursOn(),
                anniversary.getSubjectUserId(),
                anniversary.isNotifyEnabled());
    }

    public record AnniversaryRequest(
            String kind,
            String title,
            String recurrence,
            Integer month,
            Integer day,
            LocalDate occursOn,
            UUID subjectUserId) {
    }

    private record Normalized(
            String kind,
            String title,
            String recurrence,
            Integer month,
            Integer day,
            LocalDate occursOn,
            UUID subjectUserId) {
    }

    public record AnniversaryResponse(
            UUID id,
            String kind,
            String title,
            String recurrence,
            Integer month,
            Integer day,
            LocalDate occursOn,
            UUID subjectUserId,
            boolean notifyEnabled) {
    }

    public record UpcomingResponse(
            String source,
            String kind,
            String title,
            LocalDate occursOn,
            int daysUntil,
            UUID id) {
    }
}
