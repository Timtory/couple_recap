package com.ourmoments.recap;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ourmoments.anniversary.AnniversaryCalculator;
import com.ourmoments.common.error.ApiException;
import com.ourmoments.common.security.CurrentUser;
import com.ourmoments.couple.Couple;
import com.ourmoments.couple.CoupleMember;
import com.ourmoments.couple.CoupleMemberRepository;
import com.ourmoments.couple.CoupleRepository;
import com.ourmoments.couple.CoupleService;
import com.ourmoments.memory.Memory;
import com.ourmoments.memory.MemoryRepository;
import com.ourmoments.photo.Photo;
import com.ourmoments.photo.PhotoLike;
import com.ourmoments.photo.PhotoLikeRepository;
import com.ourmoments.photo.PhotoMetadata;
import com.ourmoments.photo.PhotoMetadataRepository;
import com.ourmoments.photo.PhotoRepository;
import com.ourmoments.photo.PhotoStorage;
import com.ourmoments.place.Geo;
import com.ourmoments.place.Place;
import com.ourmoments.place.PlaceRepository;
import com.ourmoments.place.Visit;
import com.ourmoments.place.VisitRepository;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class RecapService {

    private static final int SCHEMA_VERSION = 1;

    private final CoupleService coupleService;
    private final CoupleRepository couples;
    private final CoupleMemberRepository members;
    private final RecapRepository recaps;
    private final PhotoRepository photos;
    private final PhotoMetadataRepository metadata;
    private final PhotoLikeRepository likes;
    private final MemoryRepository memories;
    private final PlaceRepository places;
    private final VisitRepository visits;
    private final PhotoStorage storage;
    private final ObjectMapper mapper;
    private final Clock clock;

    public RecapService(
            CoupleService coupleService,
            CoupleRepository couples,
            CoupleMemberRepository members,
            RecapRepository recaps,
            PhotoRepository photos,
            PhotoMetadataRepository metadata,
            PhotoLikeRepository likes,
            MemoryRepository memories,
            PlaceRepository places,
            VisitRepository visits,
            PhotoStorage storage,
            ObjectMapper mapper,
            Clock clock) {
        this.coupleService = coupleService;
        this.couples = couples;
        this.members = members;
        this.recaps = recaps;
        this.photos = photos;
        this.metadata = metadata;
        this.likes = likes;
        this.memories = memories;
        this.places = places;
        this.visits = visits;
        this.storage = storage;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Transactional
    public Archive archive(CurrentUser current) {
        Couple couple = coupleService.requireCouple(current);
        catchUp(couple);
        LocalDate today = coupleService.today(couple);
        int startYear = couple.getRelationshipStartedOn() == null
                ? today.getYear()
                : Math.min(couple.getRelationshipStartedOn().getYear(), today.getYear());
        List<YearArchive> years = new ArrayList<>();
        for (int year = today.getYear(); year >= startYear; year--) {
            List<ArchiveItem> items = new ArrayList<>();
            for (int quarter = 1; quarter <= 4; quarter++) {
                items.add(item(ensure(couple, "QUARTERLY", year, (short) quarter), today));
            }
            items.add(item(ensure(couple, "YEARLY", year, null), today));
            years.add(new YearArchive(year, items));
        }
        return new Archive(years);
    }

    @Transactional
    public NextRecap next(CurrentUser current) {
        Couple couple = coupleService.requireCouple(current);
        catchUp(couple);
        LocalDate today = coupleService.today(couple);
        LocalDate nextOn = null;
        String title = null;
        for (int year = today.getYear() - 1; year <= today.getYear() + 1; year++) {
            for (int quarter = 1; quarter <= 4; quarter++) {
                LocalDate publishOn = RecapPeriods.quarterPublishOn(year, quarter);
                if (!publishOn.isBefore(today) && (nextOn == null || publishOn.isBefore(nextOn))) {
                    nextOn = publishOn;
                    title = RecapPeriods.title("QUARTERLY", year, (short) quarter);
                }
            }
            LocalDate yearly = RecapPeriods.yearlyPublishOn(couple, year);
            if (!yearly.isBefore(today) && (nextOn == null || yearly.isBefore(nextOn))) {
                nextOn = yearly;
                title = RecapPeriods.title("YEARLY", year, null);
            }
        }
        int quarter = ((today.getMonthValue() - 1) / 3) + 1;
        LocalDate start = RecapPeriods.quarterStart(today.getYear(), quarter);
        LocalDate end = today.plusDays(1);
        Progress progress = new Progress(
                today.getYear(),
                quarter,
                photos.countReadyInRange(couple.getId(), start, end),
                memories.countDates(couple.getId(), start, end),
                placeCount(couple.getId(), start, today));
        Integer daysUntil = nextOn == null ? null : Math.toIntExact(ChronoUnit.DAYS.between(today, nextOn));
        return new NextRecap(nextOn, daysUntil, title, progress);
    }

    @Transactional
    public RecapDetail detail(CurrentUser current, UUID id) {
        Couple couple = coupleService.requireCouple(current);
        Recap recap = recaps.findByIdAndCoupleId(id, couple.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "리캡을 찾을 수 없습니다."));
        LocalDate today = coupleService.today(couple);
        if (today.isBefore(recap.getPublishOn())) {
            throw new RecapLockedException(recap.getPublishOn());
        }
        if (!"READY".equals(recap.getStatus()) || recap.getSnapshot() == null) {
            generate(couple, recap, recap.getTriggeredBy());
            recap = recaps.findByIdAndCoupleId(id, couple.getId()).orElseThrow();
        }
        if (!"READY".equals(recap.getStatus()) || recap.getSnapshot() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "RECAP_NOT_READY", "리캡을 아직 열 수 없습니다.");
        }
        return toDetail(couple, recap);
    }

    @Transactional
    public RecapDetail regenerate(CurrentUser current, UUID id) {
        Couple couple = coupleService.requireCouple(current);
        Recap recap = recaps.findByIdAndCoupleId(id, couple.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "리캡을 찾을 수 없습니다."));
        LocalDate today = coupleService.today(couple);
        if (today.isBefore(recap.getPublishOn())) {
            throw new RecapLockedException(recap.getPublishOn());
        }
        Recap currentRow = recaps.findCurrent(couple.getId(), recap.getRecapType(), recap.getYear(), recap.getQuarter())
                .orElse(recap);
        currentRow.setCurrent(false);
        recaps.saveAndFlush(currentRow);
        Recap next = Recap.scheduled(
                couple.getId(),
                currentRow.getRecapType(),
                currentRow.getYear(),
                currentRow.getQuarter(),
                currentRow.getPeriodStart(),
                currentRow.getPeriodEnd(),
                currentRow.getPublishOn());
        next.setVersion(currentRow.getVersion() + 1);
        next.setTriggeredBy("USER");
        recaps.save(currentRow);
        recaps.save(next);
        generate(couple, next, "USER");
        return toDetail(couple, next);
    }

    @Transactional(readOnly = true)
    public List<ArchiveItem> versions(CurrentUser current, UUID id) {
        Couple couple = coupleService.requireCouple(current);
        Recap recap = recaps.findByIdAndCoupleId(id, couple.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "리캡을 찾을 수 없습니다."));
        LocalDate today = coupleService.today(couple);
        return recaps.findVersions(couple.getId(), recap.getRecapType(), recap.getYear(), recap.getQuarter()).stream()
                .map(row -> item(row, today))
                .toList();
    }

    @Transactional(readOnly = true)
    public Policy policy(CurrentUser current) {
        Couple couple = coupleService.requireCouple(current);
        return new Policy(couple.getYearlyRecapMonth(), couple.getYearlyRecapDay(), couple.isYearlyRecapNextYear());
    }

    @Transactional
    public Policy updatePolicy(CurrentUser current, PolicyUpdate request) {
        Couple couple = coupleService.requireCouple(current);
        if (request.month() == null || request.day() == null || request.nextYear() == null) {
            throw ApiException.validation("month", "연말 공개일을 확인해 주세요.");
        }
        try {
            LocalDate.of(2026, request.month(), request.day());
        } catch (RuntimeException exception) {
            throw ApiException.validation("day", "연말 공개일을 확인해 주세요.");
        }
        couple.setYearlyRecapMonth(request.month().shortValue());
        couple.setYearlyRecapDay(request.day().shortValue());
        couple.setYearlyRecapNextYear(request.nextYear());
        LocalDate today = coupleService.today(couple);
        for (Recap recap : recaps.findByCoupleIdOrderByYearDescVersionDesc(couple.getId())) {
            if (!"YEARLY".equals(recap.getRecapType()) || recap.getGeneratedAt() != null) {
                continue;
            }
            if (today.isBefore(recap.getPublishOn())) {
                recap.setPublishOn(RecapPeriods.yearlyPublishOn(couple, recap.getYear()));
            }
        }
        return policy(current);
    }

    @Transactional
    public void saveAudio(CurrentUser current, MultipartFile file, boolean licenseConfirmed) {
        if (!licenseConfirmed) {
            throw ApiException.validation("licenseConfirmed", "직접 권리를 가진 파일만 등록할 수 있습니다.");
        }
        if (file == null || file.isEmpty()) {
            throw ApiException.validation("file", "음원 파일을 골라 주세요.");
        }
        Couple couple = coupleService.requireCouple(current);
        byte[] header;
        try (InputStream input = file.getInputStream()) {
            header = input.readNBytes(16);
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "음원을 읽지 못했습니다.");
        }
        AudioKind kind = AudioKind.detect(header);
        if (kind == null) {
            throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA", "MP3 또는 AAC만 올릴 수 있습니다.");
        }
        String relative = "couples/" + couple.getId() + "/recaps/audio" + kind.extension;
        Path target = storage.resolve(relative);
        try {
            Files.createDirectories(target.getParent());
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "음원을 저장하지 못했습니다.");
        }
        if (couple.getRecapAudioPath() != null && !couple.getRecapAudioPath().equals(relative)) {
            storage.deleteQuietly(couple.getRecapAudioPath());
        }
        couple.setRecapAudioPath(relative);
        couple.setRecapAudioMime(kind.mime);
    }

    @Transactional(readOnly = true)
    public StoredAudio audio(CurrentUser current) {
        Couple couple = coupleService.requireCouple(current);
        if (couple.getRecapAudioPath() != null) {
            Path path = storage.resolve(couple.getRecapAudioPath());
            if (Files.isRegularFile(path)) {
                return new StoredAudio(
                        new FileSystemResource(path),
                        couple.getRecapAudioMime() == null ? "audio/mpeg" : couple.getRecapAudioMime());
            }
        }
        ClassPathResource fallback = new ClassPathResource("recap/our-moments-upbeat.wav");
        if (!fallback.exists()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "등록된 배경음이 없습니다.");
        }
        return new StoredAudio(fallback, "audio/wav");
    }

    @Transactional
    public void deleteAudio(CurrentUser current) {
        Couple couple = coupleService.requireCouple(current);
        storage.deleteQuietly(couple.getRecapAudioPath());
        couple.setRecapAudioPath(null);
        couple.setRecapAudioMime(null);
    }

    @Transactional
    public void catchUpAll() {
        for (Couple couple : couples.findAll()) {
            catchUp(couple);
        }
    }

    private void catchUp(Couple couple) {
        LocalDate today = coupleService.today(couple);
        int startYear = couple.getRelationshipStartedOn() == null
                ? today.getYear()
                : Math.min(couple.getRelationshipStartedOn().getYear(), today.getYear());
        for (int year = startYear; year <= today.getYear(); year++) {
            for (int quarter = 1; quarter <= 4; quarter++) {
                Recap recap = ensure(couple, "QUARTERLY", year, (short) quarter);
                if (!today.isBefore(recap.getPublishOn()) && !"READY".equals(recap.getStatus())) {
                    generate(couple, recap, "SCHEDULER");
                }
            }
            Recap yearly = ensure(couple, "YEARLY", year, null);
            if (!today.isBefore(yearly.getPublishOn()) && !"READY".equals(yearly.getStatus())) {
                generate(couple, yearly, "SCHEDULER");
            }
        }
    }

    private Recap ensure(Couple couple, String type, int year, Short quarter) {
        return recaps.findCurrent(couple.getId(), type, year, quarter).orElseGet(() -> {
            LocalDate start = "YEARLY".equals(type) ? LocalDate.of(year, 1, 1) : RecapPeriods.quarterStart(year, quarter);
            LocalDate end = "YEARLY".equals(type) ? LocalDate.of(year, 12, 31) : RecapPeriods.quarterEnd(year, quarter);
            LocalDate publishOn = "YEARLY".equals(type)
                    ? RecapPeriods.yearlyPublishOn(couple, year)
                    : RecapPeriods.quarterPublishOn(year, quarter);
            return recaps.save(Recap.scheduled(couple.getId(), type, year, quarter, start, end, publishOn));
        });
    }

    private void generate(Couple couple, Recap recap, String triggeredBy) {
        recap.setStatus("GENERATING");
        recap.setTriggeredBy(triggeredBy);
        recap.setErrorMessage(null);
        recaps.save(recap);
        try {
            LocalDate today = coupleService.today(couple);
            LocalDate cutoff = today.isAfter(recap.getPeriodEnd()) ? recap.getPeriodEnd() : today;
            if (cutoff.isBefore(recap.getPeriodStart())) {
                cutoff = recap.getPeriodStart();
            }
            recap.setCutoffOn(cutoff);
            recap.setPartial(cutoff.isBefore(recap.getPeriodEnd()));
            recap.setSnapshot(mapper.writeValueAsString(buildSnapshot(couple, recap)));
            recap.setStatus("READY");
            recap.setGeneratedAt(Instant.now(clock));
            recap.setSchemaVersion(SCHEMA_VERSION);
        } catch (RuntimeException | JsonProcessingException exception) {
            recap.setStatus("FAILED");
            recap.setSnapshot(null);
            recap.setErrorMessage("생성에 실패했습니다.");
        }
        recaps.save(recap);
    }

    private Map<String, Object> buildSnapshot(Couple couple, Recap recap) {
        LocalDate start = recap.getPeriodStart();
        LocalDate endExclusive = recap.getCutoffOn().plusDays(1);
        List<Photo> periodPhotos = photos.readyInRange(couple.getId(), start, endExclusive);
        List<Memory> periodMemories = memories.between(couple.getId(), start, endExclusive);
        List<Visit> periodVisits = visits.findByCoupleId(couple.getId()).stream()
                .filter(visit -> !visit.getVisitDate().isBefore(start) && visit.getVisitDate().isBefore(endExclusive))
                .toList();
        Map<UUID, Place> placeById = new HashMap<>();
        for (Place place : places.findByCoupleIdAndDeletedAtIsNullOrderByCreatedAtAsc(couple.getId())) {
            placeById.put(place.getId(), place);
        }
        Map<UUID, Long> visitCounts = new HashMap<>();
        Set<String> regions = new HashSet<>();
        for (Visit visit : periodVisits) {
            visitCounts.merge(visit.getPlaceId(), 1L, Long::sum);
            Place place = placeById.get(visit.getPlaceId());
            if (place != null) {
                String key = Geo.regionKey(place.getCountryCode(), place.getAdmin1(), place.getAdmin2());
                if (key != null) {
                    regions.add(key);
                }
            }
        }
        Map<UUID, Long> likeCounts = likeCounts(periodPhotos);
        UUID cover = coverPhoto(periodPhotos, periodMemories, likeCounts);
        List<UUID> topLiked = periodPhotos.stream()
                .sorted(Comparator
                        .comparing((Photo photo) -> likeCounts.getOrDefault(photo.getId(), 0L)).reversed()
                        .thenComparing(this::sortTime, Comparator.reverseOrder()))
                .filter(photo -> likeCounts.getOrDefault(photo.getId(), 0L) > 0)
                .map(Photo::getId)
                .limit(5)
                .toList();
        List<UUID> memberIds = members.findByCoupleId(couple.getId()).stream().map(CoupleMember::getUserId).toList();
        List<UUID> bothLiked = periodPhotos.stream()
                .filter(photo -> likedByAll(photo.getId(), memberIds))
                .map(Photo::getId)
                .toList();
        UUID topPlaceId = visitCounts.entrySet().stream()
                .max(Map.Entry.<UUID, Long>comparingByValue()
                        .thenComparing(entry -> latestVisit(periodVisits, entry.getKey())))
                .map(Map.Entry::getKey)
                .orElse(null);
        List<Map<String, Object>> newPlaces = newPlaces(couple.getId(), start, recap.getCutoffOn(), placeById);
        Map<String, Object> farthest = farthest(couple, visitCounts.keySet(), placeById);
        List<Map<String, Object>> months = months(couple.getId(), recap, periodPhotos, periodMemories);
        List<Map<String, Object>> mapPoints = mapPoints(periodVisits, placeById);
        List<UUID> randomIds = randomPhotos(periodPhotos, recap.getId());
        Map<String, Object> previous = previousYear(couple, recap);
        Map<String, Object> counts = new LinkedHashMap<>();
        counts.put("photos", periodPhotos.size());
        counts.put("memoryDays", memories.countDates(couple.getId(), start, endExclusive));
        counts.put("places", visitCounts.size());
        counts.put("regions", regions.size());
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("schemaVersion", SCHEMA_VERSION);
        snapshot.put("period", Map.of("start", start.toString(), "end", recap.getPeriodEnd().toString()));
        snapshot.put("cutoffOn", recap.getCutoffOn().toString());
        snapshot.put("partial", recap.isPartial());
        snapshot.put("counts", counts);
        snapshot.put("coverPhotoId", cover);
        snapshot.put("topLikedPhotoIds", topLiked);
        snapshot.put("bothLikedPhotoIds", bothLiked);
        snapshot.put("topPlace", placeCard(topPlaceId, placeById, visitCounts));
        snapshot.put("newPlaces", newPlaces);
        snapshot.put("farthestPlace", farthest);
        snapshot.put("months", months);
        snapshot.put("mapPoints", mapPoints);
        snapshot.put("randomPhotoIds", randomIds);
        snapshot.put("previousYearCounts", previous);
        snapshot.put("slides", "YEARLY".equals(recap.getRecapType())
                ? yearlySlides(couple, recap, counts, cover, months, topPlaceId, placeById, visitCounts, newPlaces, farthest, topLiked, bothLiked, randomIds, periodPhotos, previous)
                : quarterlySlides(recap, counts, cover, months, periodMemories, topPlaceId, placeById, visitCounts, newPlaces, mapPoints, topLiked, randomIds));
        return snapshot;
    }

    private List<Map<String, Object>> quarterlySlides(
            Recap recap,
            Map<String, Object> counts,
            UUID cover,
            List<Map<String, Object>> months,
            List<Memory> periodMemories,
            UUID topPlaceId,
            Map<UUID, Place> placeById,
            Map<UUID, Long> visitCounts,
            List<Map<String, Object>> newPlaces,
            List<Map<String, Object>> mapPoints,
            List<UUID> topLiked,
            List<UUID> randomIds) {
        List<Map<String, Object>> slides = new ArrayList<>();
        slides.add(opening(recap));
        if (cover != null) {
            slides.add(slide("COVER", "대표 사진", null, List.of(cover), counts));
        }
        slides.add(slide("COUNTS", "이번 기간", null, List.of(), counts));
        List<UUID> monthCovers = months.stream()
                .map(month -> (UUID) month.get("coverPhotoId"))
                .filter(id -> id != null)
                .limit(3)
                .toList();
        if (!monthCovers.isEmpty()) {
            slides.add(slide("MONTH_COVERS", "월별 표지", null, monthCovers, counts));
        }
        Map<String, Object> topMonth = topMonth(months);
        if (topMonth != null && !periodMemories.isEmpty()) {
            slides.add(slide("TOP_MONTH", "데이트를 가장 많이 한 달", topMonth.get("month") + "월", List.of(), counts));
        }
        if (topPlaceId != null) {
            Place place = placeById.get(topPlaceId);
            slides.add(slide("TOP_PLACE", "가장 많이 방문한 장소", place == null ? null : place.getName(), List.of(), counts));
        }
        if (!newPlaces.isEmpty()) {
            slides.add(slide("NEW_PLACES", "새로 간 장소", newPlaces.size() + "곳", List.of(), counts));
        }
        if (!mapPoints.isEmpty()) {
            slides.add(slide("MAP", "방문 지도", null, List.of(), counts));
        }
        if (!topLiked.isEmpty()) {
            slides.add(slide("TOP_LIKED", "좋아요가 많은 사진", null, topLiked, counts));
        }
        if (!randomIds.isEmpty()) {
            slides.add(slide("RANDOM", "그때 그 사진", null, randomIds, counts));
        }
        slides.add(slide("ENDING", "다음 분기를 기다리며", "또 하나의 계절을 함께 남겨 요.", List.of(), counts));
        return slides;
    }

    private List<Map<String, Object>> yearlySlides(
            Couple couple,
            Recap recap,
            Map<String, Object> counts,
            UUID cover,
            List<Map<String, Object>> months,
            UUID topPlaceId,
            Map<UUID, Place> placeById,
            Map<UUID, Long> visitCounts,
            List<Map<String, Object>> newPlaces,
            Map<String, Object> farthest,
            List<UUID> topLiked,
            List<UUID> bothLiked,
            List<UUID> randomIds,
            List<Photo> periodPhotos,
            Map<String, Object> previous) {
        List<Map<String, Object>> slides = new ArrayList<>();
        slides.add(opening(recap));
        if (couple.getRelationshipStartedOn() != null) {
            Integer yearDays = daysInYear(couple.getRelationshipStartedOn(), recap.getYear(), recap.getCutoffOn());
            Integer totalDays = AnniversaryCalculator.daysTogether(couple.getRelationshipStartedOn(), recap.getCutoffOn());
            if (yearDays != null) {
                slides.add(slide("DAYS_THIS_YEAR", "올해 함께한 날", yearDays + "일", List.of(), counts));
            }
            if (totalDays != null) {
                slides.add(slide("DAYS_TOTAL", "사귄 지", totalDays + "일", List.of(), counts));
            }
        }
        slides.add(slide("COUNTS", "올해의 기록", null, List.of(), counts));
        Map<String, Object> memoryMonth = topMonth(months);
        if (memoryMonth != null) {
            slides.add(slide("TOP_MONTH", "데이트를 가장 많이 한 달", memoryMonth.get("month") + "월", List.of(), counts));
        }
        Map<String, Object> photoMonth = topPhotoMonth(months);
        if (photoMonth != null) {
            slides.add(slide("PHOTO_MONTH", "사진을 가장 많이 찍은 달", photoMonth.get("month") + "월", List.of(), counts));
        }
        if (topPlaceId != null) {
            Place place = placeById.get(topPlaceId);
            slides.add(slide("TOP_PLACE", "가장 많이 방문한 장소", place == null ? null : place.getName(), List.of(), counts));
        }
        if (farthest != null) {
            slides.add(slide("FARTHEST", "가장 먼 장소", String.valueOf(farthest.get("name")), List.of(), counts));
        }
        if (!newPlaces.isEmpty()) {
            slides.add(slide("NEW_PLACES", "올해 처음 간 장소", newPlaces.size() + "곳", List.of(), counts));
        }
        slides.add(slide("YEAR_COVERS", "열두 달", null, months.stream().map(month -> (UUID) month.get("coverPhotoId")).toList(), counts));
        slides.add(slide("QUARTER_COMPARE", "분기별 기록", null, List.of(), counts));
        Photo first = firstPhoto(periodPhotos);
        Photo last = lastPhoto(periodPhotos);
        if (first != null && last != null) {
            slides.add(slide("FIRST_LAST_PHOTO", "올해의 첫 사진과 마지막 사진", null, List.of(first.getId(), last.getId()), counts));
        }
        if (!topLiked.isEmpty()) {
            slides.add(slide("TOP_LIKED", "좋아요가 많은 사진", null, topLiked, counts));
        }
        if (!bothLiked.isEmpty()) {
            slides.add(slide("BOTH_LIKED", "둘 다 좋아요한 사진", null, bothLiked, counts));
        }
        if (!randomIds.isEmpty()) {
            slides.add(slide("RANDOM", "올해의 장면", null, randomIds, counts));
        }
        if (!visitCounts.isEmpty()) {
            slides.add(slide("MAP", "한 해 지도", null, List.of(), counts));
        }
        if (previous != null) {
            slides.add(slide("PREVIOUS_YEAR", "작년과 비교", null, List.of(), counts));
        }
        if (cover != null) {
            slides.add(slide("COVER", "대표 사진", null, List.of(cover), counts));
        }
        slides.add(slide("ENDING", "다음 해를 기다리며", "올해도 함께해 줘서 고마워요.", List.of(), counts));
        return slides;
    }

    private Map<String, Object> opening(Recap recap) {
        String body = recap.isPartial()
                ? "집계 기준 " + recap.getCutoffOn() + ", " + recap.getCutoffOn().plusDays(1) + " 이후는 포함되지 않음"
                : RecapPeriods.title(recap.getRecapType(), recap.getYear(), recap.getQuarter());
        return slide("OPENING", RecapPeriods.title(recap.getRecapType(), recap.getYear(), recap.getQuarter()), body, List.of(), Map.of());
    }

    private Map<String, Object> slide(String type, String title, String body, List<UUID> photoIds, Map<String, Object> counts) {
        Map<String, Object> slide = new LinkedHashMap<>();
        slide.put("type", type);
        slide.put("title", title);
        slide.put("body", body);
        slide.put("photoIds", photoIds);
        slide.put("counts", counts);
        return slide;
    }

    private RecapDetail toDetail(Couple couple, Recap recap) {
        try {
            JsonNode snapshot = mapper.readTree(recap.getSnapshot());
            List<UUID> hidden = new ArrayList<>();
            collectPhotoIds(snapshot, hidden);
            List<UUID> hiddenPhotoIds = hidden.stream()
                    .distinct()
                    .filter(id -> photos.findByIdAndCoupleId(id, couple.getId())
                            .filter(photo -> photo.getDeletedAt() == null && "READY".equals(photo.getStatus()))
                            .isEmpty())
                    .toList();
            return new RecapDetail(
                    recap.getId(),
                    recap.getRecapType(),
                    recap.getYear(),
                    recap.getQuarter(),
                    recap.getPeriodStart(),
                    recap.getPeriodEnd(),
                    recap.getCutoffOn(),
                    recap.isPartial(),
                    recap.getPublishOn(),
                    recap.getVersion(),
                    recap.isCurrent(),
                    recap.getGeneratedAt(),
                    snapshot,
                    hiddenPhotoIds,
                    true);
        } catch (JsonProcessingException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "RECAP_NOT_READY", "리캡을 아직 열 수 없습니다.");
        }
    }

    private void collectPhotoIds(JsonNode node, List<UUID> ids) {
        if (node == null) {
            return;
        }
        if (node.isArray()) {
            node.forEach(child -> collectPhotoIds(child, ids));
            return;
        }
        if (node.isObject()) {
            node.fields().forEachRemaining(entry -> {
                if (("coverPhotoId".equals(entry.getKey()) || entry.getKey().endsWith("PhotoId")) && entry.getValue().isTextual()) {
                    ids.add(UUID.fromString(entry.getValue().asText()));
                } else if (entry.getKey().endsWith("PhotoIds") && entry.getValue().isArray()) {
                    entry.getValue().forEach(item -> {
                        if (item.isTextual()) {
                            ids.add(UUID.fromString(item.asText()));
                        }
                    });
                } else {
                    collectPhotoIds(entry.getValue(), ids);
                }
            });
        }
    }

    private ArchiveItem item(Recap recap, LocalDate today) {
        boolean locked = today.isBefore(recap.getPublishOn());
        return new ArchiveItem(
                recap.getId(),
                recap.getRecapType(),
                recap.getYear(),
                recap.getQuarter(),
                RecapPeriods.title(recap.getRecapType(), recap.getYear(), recap.getQuarter()),
                recap.getPublishOn(),
                locked,
                recap.getStatus(),
                recap.getVersion(),
                recap.isCurrent(),
                recap.isPartial());
    }

    private Map<UUID, Long> likeCounts(List<Photo> periodPhotos) {
        Map<UUID, Long> counts = new HashMap<>();
        if (periodPhotos.isEmpty()) {
            return counts;
        }
        for (PhotoLike like : likes.findByPhotoIdIn(periodPhotos.stream().map(Photo::getId).toList())) {
            counts.merge(like.getPhotoId(), 1L, Long::sum);
        }
        return counts;
    }

    private boolean likedByAll(UUID photoId, List<UUID> memberIds) {
        if (memberIds.isEmpty()) {
            return false;
        }
        for (UUID memberId : memberIds) {
            if (!likes.existsByPhotoIdAndUserId(photoId, memberId)) {
                return false;
            }
        }
        return true;
    }

    private UUID coverPhoto(List<Photo> periodPhotos, List<Memory> periodMemories, Map<UUID, Long> likeCounts) {
        Photo liked = null;
        long best = 0;
        for (Photo photo : periodPhotos) {
            long count = likeCounts.getOrDefault(photo.getId(), 0L);
            if (count > best) {
                best = count;
                liked = photo;
            }
        }
        if (liked != null && best > 0) {
            return liked.getId();
        }
        for (Memory memory : periodMemories) {
            if (memory.getCoverPhotoId() != null
                    && periodPhotos.stream().anyMatch(photo -> photo.getId().equals(memory.getCoverPhotoId()))) {
                return memory.getCoverPhotoId();
            }
        }
        return periodPhotos.stream().findFirst().map(Photo::getId).orElse(null);
    }

    private LocalDateTime sortTime(Photo photo) {
        return metadata.findById(photo.getId()).map(PhotoMetadata::getTakenAtLocal).orElse(LocalDateTime.MIN);
    }

    private LocalDate latestVisit(List<Visit> visits, UUID placeId) {
        return visits.stream()
                .filter(visit -> visit.getPlaceId().equals(placeId))
                .map(Visit::getVisitDate)
                .max(LocalDate::compareTo)
                .orElse(LocalDate.MIN);
    }

    private List<Map<String, Object>> newPlaces(UUID coupleId, LocalDate start, LocalDate cutoff, Map<UUID, Place> placeById) {
        Map<UUID, LocalDate> first = new HashMap<>();
        for (Visit visit : visits.findByCoupleId(coupleId)) {
            first.merge(visit.getPlaceId(), visit.getVisitDate(), (left, right) -> left.isBefore(right) ? left : right);
        }
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map.Entry<UUID, LocalDate> entry : first.entrySet()) {
            if (entry.getValue().isBefore(start) || entry.getValue().isAfter(cutoff)) {
                continue;
            }
            Place place = placeById.get(entry.getKey());
            if (place == null) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", place.getId());
            item.put("name", place.getName());
            item.put("firstVisitOn", entry.getValue().toString());
            items.add(item);
        }
        return items;
    }

    private Map<String, Object> farthest(Couple couple, Set<UUID> placeIds, Map<UUID, Place> placeById) {
        if (couple.getHomeLatitude() == null || couple.getHomeLongitude() == null) {
            return null;
        }
        Place winner = null;
        double best = -1;
        for (UUID placeId : placeIds) {
            Place place = placeById.get(placeId);
            if (place == null) {
                continue;
            }
            double distance = Geo.meters(couple.getHomeLatitude(), couple.getHomeLongitude(), place.getLatitude(), place.getLongitude());
            if (distance > best) {
                best = distance;
                winner = place;
            }
        }
        if (winner == null) {
            return null;
        }
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", winner.getId());
        item.put("name", winner.getName());
        item.put("meters", Math.round(best));
        return item;
    }

    private List<Map<String, Object>> months(UUID coupleId, Recap recap, List<Photo> periodPhotos, List<Memory> periodMemories) {
        List<Map<String, Object>> months = new ArrayList<>();
        int from = recap.getPeriodStart().getMonthValue();
        int to = recap.getCutoffOn().getMonthValue();
        if ("YEARLY".equals(recap.getRecapType())) {
            from = 1;
            to = 12;
        }
        for (int month = from; month <= to; month++) {
            int current = month;
            LocalDate start = LocalDate.of(recap.getYear(), month, 1);
            LocalDate end = start.plusMonths(1);
            List<Photo> monthPhotos = periodPhotos.stream()
                    .filter(photo -> !photo.getCountedOn().isBefore(start) && photo.getCountedOn().isBefore(end))
                    .toList();
            long memoryDays = periodMemories.stream()
                    .map(Memory::getMemoryDate)
                    .filter(date -> !date.isBefore(start) && date.isBefore(end))
                    .distinct()
                    .count();
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("month", current);
            item.put("photoCount", monthPhotos.size());
            item.put("memoryDays", memoryDays);
            item.put("coverPhotoId", monthPhotos.stream().findFirst().map(Photo::getId).orElse(null));
            months.add(item);
        }
        return months;
    }

    private List<Map<String, Object>> mapPoints(List<Visit> periodVisits, Map<UUID, Place> placeById) {
        Map<UUID, List<Visit>> byPlace = new HashMap<>();
        for (Visit visit : periodVisits) {
            byPlace.computeIfAbsent(visit.getPlaceId(), key -> new ArrayList<>()).add(visit);
        }
        List<Map<String, Object>> points = new ArrayList<>();
        for (Map.Entry<UUID, List<Visit>> entry : byPlace.entrySet()) {
            Place place = placeById.get(entry.getKey());
            if (place == null) {
                continue;
            }
            LocalDate first = entry.getValue().stream().map(Visit::getVisitDate).min(LocalDate::compareTo).orElse(null);
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("placeId", place.getId());
            point.put("name", place.getName());
            point.put("latitude", place.getLatitude());
            point.put("longitude", place.getLongitude());
            point.put("firstVisitOn", first == null ? null : first.toString());
            point.put("visitCount", entry.getValue().size());
            points.add(point);
        }
        points.sort(Comparator.comparing(point -> String.valueOf(point.get("firstVisitOn"))));
        return points;
    }

    private List<UUID> randomPhotos(List<Photo> periodPhotos, UUID recapId) {
        List<Photo> copy = new ArrayList<>(periodPhotos);
        copy.sort(Comparator.comparing(Photo::getId));
        java.util.Collections.shuffle(copy, new Random(recapId.getMostSignificantBits()));
        return copy.stream().limit(8).map(Photo::getId).toList();
    }

    private Map<String, Object> previousYear(Couple couple, Recap recap) {
        if (!"YEARLY".equals(recap.getRecapType())) {
            return null;
        }
        LocalDate start = LocalDate.of(recap.getYear() - 1, 1, 1);
        LocalDate end = LocalDate.of(recap.getYear(), 1, 1);
        long photoCount = photos.countReadyInRange(couple.getId(), start, end);
        long memoryDays = memories.countDates(couple.getId(), start, end);
        if (photoCount == 0 && memoryDays == 0) {
            return null;
        }
        Map<String, Object> previous = new LinkedHashMap<>();
        previous.put("photos", photoCount);
        previous.put("memoryDays", memoryDays);
        previous.put("places", placeCount(couple.getId(), start, end.minusDays(1)));
        return previous;
    }

    private long placeCount(UUID coupleId, LocalDate start, LocalDate cutoff) {
        return visits.findByCoupleId(coupleId).stream()
                .filter(visit -> !visit.getVisitDate().isBefore(start) && !visit.getVisitDate().isAfter(cutoff))
                .map(Visit::getPlaceId)
                .distinct()
                .count();
    }

    private Map<String, Object> placeCard(UUID placeId, Map<UUID, Place> placeById, Map<UUID, Long> visitCounts) {
        if (placeId == null) {
            return null;
        }
        Place place = placeById.get(placeId);
        if (place == null) {
            return null;
        }
        Map<String, Object> card = new LinkedHashMap<>();
        card.put("id", place.getId());
        card.put("name", place.getName());
        card.put("visitCount", visitCounts.getOrDefault(placeId, 0L));
        return card;
    }

    private Map<String, Object> topMonth(List<Map<String, Object>> months) {
        return months.stream()
                .filter(month -> ((Number) month.get("memoryDays")).longValue() > 0)
                .max(Comparator.comparing(month -> ((Number) month.get("memoryDays")).longValue()))
                .orElse(null);
    }

    private Map<String, Object> topPhotoMonth(List<Map<String, Object>> months) {
        return months.stream()
                .filter(month -> ((Number) month.get("photoCount")).longValue() > 0)
                .max(Comparator.comparing(month -> ((Number) month.get("photoCount")).longValue()))
                .orElse(null);
    }

    private Integer daysInYear(LocalDate start, int year, LocalDate cutoff) {
        LocalDate from = start.isAfter(LocalDate.of(year, 1, 1)) ? start : LocalDate.of(year, 1, 1);
        if (from.isAfter(cutoff)) {
            return null;
        }
        return Math.toIntExact(ChronoUnit.DAYS.between(from, cutoff) + 1);
    }

    private Photo firstPhoto(List<Photo> photos) {
        return photos.stream().min(photoOrder()).orElse(null);
    }

    private Photo lastPhoto(List<Photo> photos) {
        return photos.stream().max(photoOrder()).orElse(null);
    }

    private Comparator<Photo> photoOrder() {
        return Comparator.comparing(Photo::getCountedOn).thenComparing(this::sortTime).thenComparing(Photo::getId);
    }

    public record Archive(List<YearArchive> years) {
    }

    public record YearArchive(int year, List<ArchiveItem> items) {
    }

    public record ArchiveItem(
            UUID id,
            String recapType,
            int year,
            Short quarter,
            String title,
            LocalDate publishOn,
            boolean locked,
            String status,
            int version,
            boolean current,
            boolean partial) {
    }

    public record NextRecap(LocalDate publishOn, Integer daysUntil, String title, Progress progress) {
    }

    public record Progress(int year, int quarter, long photoCount, long memoryDays, long placeCount) {
    }

    public record RecapDetail(
            UUID id,
            String recapType,
            int year,
            Short quarter,
            LocalDate periodStart,
            LocalDate periodEnd,
            LocalDate cutoffOn,
            boolean partial,
            LocalDate publishOn,
            int version,
            boolean current,
            Instant generatedAt,
            JsonNode snapshot,
            List<UUID> hiddenPhotoIds,
            boolean hasAudio) {
    }

    public record Policy(int month, int day, boolean nextYear) {
    }

    public record PolicyUpdate(Integer month, Integer day, Boolean nextYear) {
    }

    public record StoredAudio(Resource resource, String mimeType) {
    }

    private enum AudioKind {
        MP3("audio/mpeg", ".mp3"),
        AAC("audio/mp4", ".m4a");

        private final String mime;
        private final String extension;

        AudioKind(String mime, String extension) {
            this.mime = mime;
            this.extension = extension;
        }

        static AudioKind detect(byte[] header) {
            if (header.length >= 3 && header[0] == 'I' && header[1] == 'D' && header[2] == '3') {
                return MP3;
            }
            if (header.length >= 2 && (header[0] & 0xFF) == 0xFF && (header[1] & 0xE0) == 0xE0) {
                return MP3;
            }
            if (header.length >= 8 && header[4] == 'f' && header[5] == 't' && header[6] == 'y' && header[7] == 'p') {
                return AAC;
            }
            return null;
        }
    }
}
