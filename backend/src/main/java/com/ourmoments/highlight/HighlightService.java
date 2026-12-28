package com.ourmoments.highlight;

import com.ourmoments.common.error.ApiException;
import com.ourmoments.common.security.CurrentUser;
import com.ourmoments.couple.Couple;
import com.ourmoments.couple.CoupleService;
import com.ourmoments.memory.MemoryService;
import com.ourmoments.photo.Photo;
import com.ourmoments.photo.PhotoRepository;
import com.ourmoments.photo.PhotoService;
import com.ourmoments.place.PlaceService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class HighlightService {

    private static final List<String> SLOTS = List.of("RANDOM", "LAST_YEAR_TODAY", "LAST_YEAR_MONTH", "SAME_SEASON");

    private final CoupleService couples;
    private final PhotoService photoService;
    private final PhotoRepository photos;
    private final MemoryService memories;
    private final PlaceService places;
    private final MonthlyHighlightRepository highlights;
    private final DailyMemoryPickRepository picks;
    private final TransactionTemplate fresh;

    public HighlightService(
            CoupleService couples,
            PhotoService photoService,
            PhotoRepository photos,
            MemoryService memories,
            PlaceService places,
            MonthlyHighlightRepository highlights,
            DailyMemoryPickRepository picks,
            PlatformTransactionManager transactions) {
        this.couples = couples;
        this.photoService = photoService;
        this.photos = photos;
        this.memories = memories;
        this.places = places;
        this.highlights = highlights;
        this.picks = picks;
        this.fresh = new TransactionTemplate(transactions);
        this.fresh.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional
    public MonthStats month(CurrentUser current, int year, int month) {
        if (month < 1 || month > 12 || year < 1900 || year > 9999) {
            throw ApiException.validation("month", "연도와 월을 확인해 주세요.");
        }
        Couple couple = couples.requireCouple(current);
        return stats(couple, year, month);
    }

    @Transactional
    public MonthStats pin(CurrentUser current, int year, int month, UUID photoId) {
        if (month < 1 || month > 12) {
            throw ApiException.validation("month", "연도와 월을 확인해 주세요.");
        }
        Couple couple = couples.requireCouple(current);
        MonthlyHighlight row = highlights.findById(new MonthlyHighlight.Key(couple.getId(), year, month))
                .orElseGet(() -> highlights.save(new MonthlyHighlight(couple.getId(), year, month)));
        if (photoId == null) {
            row.setCoverPhotoId(null);
            row.setCoverSelectedByUser(false);
        } else {
            LocalDate start = LocalDate.of(year, month, 1);
            Photo photo = photoService.visibleReady(couple.getId(), photoId);
            if (photo.getCountedOn().isBefore(start) || !photo.getCountedOn().isBefore(start.plusMonths(1))) {
                throw ApiException.validation("photoId", "그 달의 사진만 표지로 고정할 수 있습니다.");
            }
            row.setCoverPhotoId(photoId);
            row.setCoverSelectedByUser(true);
        }
        return stats(couple, year, month);
    }

    @Transactional
    public List<PickCard> today(CurrentUser current) {
        Couple couple = couples.requireCouple(current);
        LocalDate today = photoService.today(couple);
        ensure(couple.getId(), today);
        List<PickCard> cards = new ArrayList<>();
        for (DailyMemoryPick pick : picks.findByCoupleIdAndPickDate(couple.getId(), today)) {
            if (pick.getPhotoId() == null) {
                continue;
            }
            try {
                Photo photo = photoService.visibleReady(couple.getId(), pick.getPhotoId());
                cards.add(new PickCard(pick.getSlot(), photo.getId(), pick.getMemoryId(), photo.getTakenOn(), photo.getCaption()));
            } catch (ApiException ignored) {
                // 숨긴 사진은 카드에서 뺀다.
            }
        }
        return cards;
    }

    private MonthStats stats(Couple couple, int year, int month) {
        LocalDate start = LocalDate.of(year, month, 1);
        LocalDate end = start.plusMonths(1);
        LocalDate previousStart = start.minusMonths(1);
        long photoCount = photos.countReadyInRange(couple.getId(), start, end);
        long dateCount = memories.dateCount(couple.getId(), start, end);
        long previousPhotoCount = photos.countReadyInRange(couple.getId(), previousStart, start);
        long previousDateCount = memories.dateCount(couple.getId(), previousStart, start);
        MonthlyHighlight row = highlights.findById(new MonthlyHighlight.Key(couple.getId(), year, month)).orElse(null);
        UUID cover = null;
        boolean pinned = false;
        if (row != null && row.isCoverSelectedByUser() && row.getCoverPhotoId() != null) {
            try {
                photoService.visibleReady(couple.getId(), row.getCoverPhotoId());
                cover = row.getCoverPhotoId();
                pinned = true;
            } catch (ApiException ignored) {
                row.setCoverPhotoId(null);
                row.setCoverSelectedByUser(false);
            }
        }
        if (!pinned) {
            cover = autoCover(couple.getId(), start, end);
        }
        long placeCount = places.countPlaces(couple.getId(), start, end);
        return new MonthStats(year, month, photoCount, dateCount, placeCount, previousPhotoCount, previousDateCount, cover, pinned);
    }

    private UUID autoCover(UUID coupleId, LocalDate start, LocalDate end) {
        List<Photo> monthPhotos = photos.readyInRange(coupleId, start, end);
        Photo liked = null;
        long best = 0;
        for (Photo photo : monthPhotos) {
            long count = photoService.likeCount(photo.getId());
            if (count > best) {
                best = count;
                liked = photo;
            }
        }
        if (liked != null && best > 0) {
            return liked.getId();
        }
        UUID memoryCover = memories.recentCover(coupleId, start, end);
        if (memoryCover != null) {
            return memoryCover;
        }
        return monthPhotos.stream().findFirst().map(Photo::getId).orElse(null);
    }

    private void ensure(UUID coupleId, LocalDate today) {
        for (String slot : SLOTS) {
            boolean exists = picks.findByCoupleIdAndPickDate(coupleId, today).stream()
                    .anyMatch(pick -> slot.equals(pick.getSlot()));
            if (exists) {
                continue;
            }
            List<UUID> candidates = candidates(coupleId, today, slot);
            if (candidates.isEmpty()) {
                continue;
            }
            UUID chosen = candidates.get(index(coupleId, today, slot, candidates.size()));
            fresh.executeWithoutResult(status -> {
                boolean raced = picks.findByCoupleIdAndPickDate(coupleId, today).stream()
                        .anyMatch(pick -> slot.equals(pick.getSlot()));
                if (raced) {
                    return;
                }
                try {
                    picks.saveAndFlush(new DailyMemoryPick(coupleId, today, slot, chosen));
                } catch (DataIntegrityViolationException ignored) {
                    status.setRollbackOnly();
                }
            });
        }
    }

    private List<UUID> candidates(UUID coupleId, LocalDate today, String slot) {
        return switch (slot) {
            case "RANDOM" -> photos.readyIds(coupleId);
            case "LAST_YEAR_TODAY" -> photos.idsOn(coupleId, today.minusYears(1));
            case "LAST_YEAR_MONTH" -> {
                LocalDate start = today.minusYears(1).withDayOfMonth(1);
                yield photos.idsBetween(coupleId, start, start.plusMonths(1));
            }
            case "SAME_SEASON" -> photos.idsInMonthsBefore(coupleId, LocalDate.of(today.getYear(), 1, 1), seasonMonths(today.getMonthValue()));
            default -> List.of();
        };
    }

    private static List<Integer> seasonMonths(int month) {
        if (month >= 3 && month <= 5) {
            return List.of(3, 4, 5);
        }
        if (month >= 6 && month <= 8) {
            return List.of(6, 7, 8);
        }
        if (month >= 9 && month <= 11) {
            return List.of(9, 10, 11);
        }
        return List.of(12, 1, 2);
    }

    private static int index(UUID coupleId, LocalDate date, String slot, int size) {
        long mixed = coupleId.getMostSignificantBits() ^ coupleId.getLeastSignificantBits() ^ date.toEpochDay() ^ slot.hashCode();
        return (int) Math.floorMod(mixed, size);
    }

    public record MonthStats(
            int year,
            int month,
            long photoCount,
            long dateCount,
            long placeCount,
            long previousPhotoCount,
            long previousDateCount,
            UUID coverPhotoId,
            boolean coverPinned) {
    }

    public record PickCard(String slot, UUID photoId, UUID memoryId, LocalDate takenOn, String caption) {
    }
}
