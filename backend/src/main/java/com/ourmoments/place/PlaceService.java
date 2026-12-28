package com.ourmoments.place;

import com.ourmoments.common.error.ApiException;
import com.ourmoments.common.security.CurrentUser;
import com.ourmoments.couple.Couple;
import com.ourmoments.couple.CoupleRepository;
import com.ourmoments.couple.CoupleService;
import com.ourmoments.memory.Memory;
import com.ourmoments.memory.MemoryRepository;
import com.ourmoments.photo.Photo;
import com.ourmoments.photo.PhotoMetadata;
import com.ourmoments.photo.PhotoMetadataRepository;
import com.ourmoments.photo.PhotoProcessingJob;
import com.ourmoments.photo.PhotoProcessingJobRepository;
import com.ourmoments.photo.PhotoRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlaceService {

    private final PlaceRepository places;
    private final VisitRepository visits;
    private final GeocodeCacheRepository caches;
    private final MemoryPlaceRepository memoryPlaces;
    private final PhotoRepository photos;
    private final PhotoMetadataRepository metadata;
    private final PhotoProcessingJobRepository jobs;
    private final MemoryRepository memories;
    private final CoupleRepository couples;
    private final CoupleService coupleService;

    public PlaceService(
            PlaceRepository places,
            VisitRepository visits,
            GeocodeCacheRepository caches,
            MemoryPlaceRepository memoryPlaces,
            PhotoRepository photos,
            PhotoMetadataRepository metadata,
            PhotoProcessingJobRepository jobs,
            MemoryRepository memories,
            CoupleRepository couples,
            CoupleService coupleService) {
        this.places = places;
        this.visits = visits;
        this.caches = caches;
        this.memoryPlaces = memoryPlaces;
        this.photos = photos;
        this.metadata = metadata;
        this.jobs = jobs;
        this.memories = memories;
        this.couples = couples;
        this.coupleService = coupleService;
    }

    @Transactional
    public void syncPhoto(Photo photo, PhotoMetadata meta, boolean reassign) {
        UUID previous = photo.getPlaceId();
        if (!Geo.valid(meta.getGpsLatitude(), meta.getGpsLongitude())) {
            photo.setPlaceId(null);
            refresh(previous);
            return;
        }
        Couple couple = couples.findById(photo.getCoupleId()).orElseThrow();
        if (couple.getPlaceGroupRadiusM() == null) {
            if (reassign) {
                photo.setPlaceId(null);
            }
            refresh(previous);
            refresh(photo.getPlaceId());
            return;
        }
        if (!reassign && photo.getPlaceId() != null) {
            refresh(photo.getPlaceId());
            return;
        }
        Place place = nearest(couple.getId(), meta.getGpsLatitude(), meta.getGpsLongitude(), couple.getPlaceGroupRadiusM())
                .orElseGet(() -> createAuto(couple.getId(), meta.getGpsLatitude(), meta.getGpsLongitude()));
        photo.setPlaceId(place.getId());
        ensureGeocode(photo.getId());
        refresh(previous);
        refresh(place.getId());
    }

    @Transactional
    public void refreshPlace(UUID placeId) {
        refresh(placeId);
    }

    @Transactional
    public void replaceMemoryPlaces(UUID coupleId, UUID memoryId, List<UUID> placeIds) {
        List<UUID> ids = placeIds == null ? List.of() : new ArrayList<>(new LinkedHashSet<>(placeIds));
        if (ids.size() > 20) {
            throw ApiException.validation("placeIds", "장소는 20곳까지 연결할 수 있습니다.");
        }
        Set<UUID> affected = new HashSet<>();
        for (MemoryPlace link : memoryPlaces.findByMemoryIdOrderByPositionAsc(memoryId)) {
            affected.add(link.getPlaceId());
        }
        memoryPlaces.deleteByMemoryId(memoryId);
        memoryPlaces.flush();
        int position = 0;
        for (UUID placeId : ids) {
            requireActive(coupleId, placeId);
            memoryPlaces.save(new MemoryPlace(memoryId, placeId, position++));
            affected.add(placeId);
        }
        for (UUID placeId : affected) {
            refresh(placeId);
        }
    }

    @Transactional
    public void refreshMemory(UUID memoryId) {
        for (MemoryPlace link : memoryPlaces.findByMemoryIdOrderByPositionAsc(memoryId)) {
            refresh(link.getPlaceId());
        }
    }

    @Transactional
    public void detachMemory(UUID memoryId) {
        List<UUID> ids = memoryPlaces.findByMemoryIdOrderByPositionAsc(memoryId).stream().map(MemoryPlace::getPlaceId).toList();
        memoryPlaces.deleteByMemoryId(memoryId);
        memoryPlaces.flush();
        for (UUID id : ids) {
            refresh(id);
        }
    }

    @Transactional(readOnly = true)
    public List<PlaceRef> memoryPlaces(UUID memoryId) {
        List<PlaceRef> refs = new ArrayList<>();
        for (MemoryPlace link : memoryPlaces.findByMemoryIdOrderByPositionAsc(memoryId)) {
            places.findById(link.getPlaceId())
                    .filter(place -> place.getDeletedAt() == null)
                    .ifPresent(place -> refs.add(new PlaceRef(place.getId(), place.getName())));
        }
        return refs;
    }

    @Transactional(readOnly = true)
    public List<PlaceRef> search(UUID coupleId, String term, int limit) {
        return places.search(coupleId, term, PageRequest.of(0, limit)).stream()
                .map(place -> new PlaceRef(place.getId(), place.getName()))
                .toList();
    }

    @Transactional(readOnly = true)
    public long countPlaces(UUID coupleId, LocalDate startInclusive, LocalDate endExclusive) {
        return visits.findByCoupleId(coupleId).stream()
                .filter(visit -> !visit.getVisitDate().isBefore(startInclusive) && visit.getVisitDate().isBefore(endExclusive))
                .map(Visit::getPlaceId)
                .distinct()
                .count();
    }

    @Transactional(readOnly = true)
    public List<Marker> markers(CurrentUser current, Period period) {
        Couple couple = coupleService.requireCouple(current);
        List<Visit> coupleVisits = visits.findByCoupleId(couple.getId());
        List<Marker> markers = new ArrayList<>();
        for (Place place : places.findByCoupleIdAndDeletedAtIsNullOrderByCreatedAtAsc(couple.getId())) {
            List<Visit> matched = coupleVisits.stream()
                    .filter(visit -> visit.getPlaceId().equals(place.getId()))
                    .filter(visit -> period == null || period.includes(visit.getVisitDate()))
                    .toList();
            if (matched.isEmpty() && (period != null || !mentioned(place.getId()))) {
                continue;
            }
            LocalDate last = matched.stream().map(Visit::getVisitDate).max(Comparator.naturalOrder()).orElse(null);
            markers.add(new Marker(
                    place.getId(),
                    place.getName(),
                    place.getLatitude(),
                    place.getLongitude(),
                    matched.size(),
                    last,
                    thumbnail(place.getId())));
        }
        return markers;
    }

    @Transactional(readOnly = true)
    public PlaceDetail detail(CurrentUser current, UUID id) {
        Couple couple = coupleService.requireCouple(current);
        Place place = requireActive(couple.getId(), id);
        List<Visit> matched = visits.findByPlaceId(place.getId());
        LocalDate first = matched.stream().map(Visit::getVisitDate).min(Comparator.naturalOrder()).orElse(null);
        LocalDate last = matched.stream().map(Visit::getVisitDate).max(Comparator.naturalOrder()).orElse(null);
        long photoCount = photos.findByCoupleIdAndPlaceIdAndDeletedAtIsNull(couple.getId(), place.getId()).size();
        return toDetail(place, matched.size(), first, last, photoCount);
    }

    @Transactional
    public PlaceDetail update(CurrentUser current, UUID id, PlaceUpdate request) {
        Couple couple = coupleService.requireCouple(current);
        Place place = requireActive(couple.getId(), id);
        if (request.name() != null) {
            String name = clip(request.name(), 120);
            if (name == null) {
                throw ApiException.validation("name", "장소 이름을 입력해 주세요.");
            }
            place.setName(name);
        }
        if (request.latitude() != null || request.longitude() != null) {
            if (!Geo.valid(request.latitude(), request.longitude())) {
                throw ApiException.validation("latitude", "위도와 경도를 함께 입력해 주세요.");
            }
            place.setLatitude(Geo.coordinate(request.latitude()));
            place.setLongitude(Geo.coordinate(request.longitude()));
            place.setSource("MANUAL");
        }
        if (request.address() != null) {
            place.setAddress(clip(request.address(), 200));
        }
        if (request.countryCode() != null) {
            String code = clip(request.countryCode(), 2);
            place.setCountryCode(code == null ? null : code.toUpperCase());
        }
        if (request.countryName() != null) {
            place.setCountryName(clip(request.countryName(), 80));
        }
        if (request.admin1() != null) {
            place.setAdmin1(clip(request.admin1(), 80));
        }
        if (request.admin2() != null) {
            place.setAdmin2(clip(request.admin2(), 80));
        }
        return detail(current, id);
    }

    @Transactional
    public void merge(CurrentUser current, UUID sourceId, UUID targetId) {
        if (sourceId.equals(targetId)) {
            throw ApiException.validation("targetId", "서로 다른 장소를 선택해 주세요.");
        }
        Couple couple = coupleService.requireCouple(current);
        Place source = requireActive(couple.getId(), sourceId);
        Place target = requireActive(couple.getId(), targetId);
        mergePlaces(source, target);
    }

    @Transactional
    public void regroup(CurrentUser current) {
        Couple couple = coupleService.requireCouple(current);
        Integer radius = couple.getPlaceGroupRadiusM();
        if (radius == null) {
            throw ApiException.validation("placeGroupRadiusMeters", "반경을 먼저 정해 주세요.");
        }
        List<Place> active = new ArrayList<>(places.findByCoupleIdAndDeletedAtIsNullOrderByCreatedAtAsc(couple.getId()));
        for (Place source : active) {
            if (source.getDeletedAt() != null || "MANUAL".equals(source.getSource())) {
                continue;
            }
            Place target = null;
            double best = Double.MAX_VALUE;
            for (Place other : active) {
                if (other.getDeletedAt() != null || other.getId().equals(source.getId())) {
                    continue;
                }
                boolean older = other.getCreatedAt().isBefore(source.getCreatedAt())
                        || (other.getCreatedAt().equals(source.getCreatedAt()) && other.getId().compareTo(source.getId()) < 0);
                if (!"MANUAL".equals(other.getSource()) && !older) {
                    continue;
                }
                double distance = Geo.meters(source.getLatitude(), source.getLongitude(), other.getLatitude(), other.getLongitude());
                if (distance <= radius && distance < best) {
                    best = distance;
                    target = other;
                }
            }
            if (target != null) {
                mergePlaces(source, target);
            }
        }
        for (Photo photo : photos.findByCoupleIdAndDeletedAtIsNull(couple.getId())) {
            metadata.findById(photo.getId()).ifPresent(meta -> syncPhoto(photo, meta, true));
        }
        for (Place place : places.findByCoupleIdAndDeletedAtIsNullOrderByCreatedAtAsc(couple.getId())) {
            if (!"AUTO".equals(place.getSource()) || mentioned(place.getId())) {
                continue;
            }
            place.setDeletedAt(Instant.now());
            visits.deleteByPlaceId(place.getId());
        }
    }

    @Transactional(readOnly = true)
    public Stats stats(CurrentUser current, Period period) {
        Couple couple = coupleService.requireCouple(current);
        List<Visit> matched = visits.findByCoupleId(couple.getId()).stream()
                .filter(visit -> period == null || period.includes(visit.getVisitDate()))
                .toList();
        Map<UUID, Place> byId = new HashMap<>();
        for (Place place : places.findByCoupleIdAndDeletedAtIsNullOrderByCreatedAtAsc(couple.getId())) {
            byId.put(place.getId(), place);
        }
        Map<UUID, Long> placeCounts = new HashMap<>();
        Map<UUID, LocalDate> placeLatest = new HashMap<>();
        Map<String, Long> regionCounts = new HashMap<>();
        Map<String, LocalDate> regionLatest = new HashMap<>();
        Map<String, String> regionLabels = new HashMap<>();
        for (Visit visit : matched) {
            placeCounts.merge(visit.getPlaceId(), 1L, Long::sum);
            placeLatest.merge(visit.getPlaceId(), visit.getVisitDate(), (left, right) -> left.isAfter(right) ? left : right);
            Place place = byId.get(visit.getPlaceId());
            if (place == null) {
                continue;
            }
            String key = Geo.regionKey(place.getCountryCode(), place.getAdmin1(), place.getAdmin2());
            if (key == null) {
                continue;
            }
            regionCounts.merge(key, 1L, Long::sum);
            regionLatest.merge(key, visit.getVisitDate(), (left, right) -> left.isAfter(right) ? left : right);
            regionLabels.putIfAbsent(key, regionLabel(place));
        }
        NamedCount mostPlace = best(placeCounts, placeLatest, (id, count) -> {
            Place place = byId.get(id);
            return place == null ? null : new NamedCount(id, place.getName(), count);
        });
        RegionCount mostRegion = null;
        long bestRegion = -1;
        LocalDate bestRegionDate = null;
        for (Map.Entry<String, Long> entry : regionCounts.entrySet()) {
            LocalDate latest = regionLatest.get(entry.getKey());
            if (entry.getValue() > bestRegion || (entry.getValue() == bestRegion && latest != null && (bestRegionDate == null || latest.isAfter(bestRegionDate)))) {
                bestRegion = entry.getValue();
                bestRegionDate = latest;
                String[] parts = entry.getKey().split("\\|", -1);
                mostRegion = new RegionCount(parts[0], parts.length > 1 ? emptyToNull(parts[1]) : null, parts.length > 2 ? emptyToNull(parts[2]) : null, regionLabels.get(entry.getKey()), entry.getValue());
            }
        }
        Map<UUID, LocalDate> firstEver = new HashMap<>();
        for (Visit visit : visits.findByCoupleId(couple.getId())) {
            firstEver.merge(visit.getPlaceId(), visit.getVisitDate(), (left, right) -> left.isBefore(right) ? left : right);
        }
        List<FirstPlace> firsts = new ArrayList<>();
        for (Map.Entry<UUID, LocalDate> entry : firstEver.entrySet()) {
            if (period != null && !period.includes(entry.getValue())) {
                continue;
            }
            Place place = byId.get(entry.getKey());
            if (place != null) {
                firsts.add(new FirstPlace(place.getId(), place.getName(), entry.getValue()));
            }
        }
        firsts.sort(Comparator.comparing(FirstPlace::firstVisitOn).thenComparing(FirstPlace::id));
        Farthest farthest = null;
        if (couple.getHomeLatitude() != null && couple.getHomeLongitude() != null) {
            double bestDistance = -1;
            Place winner = null;
            for (UUID placeId : placeCounts.keySet()) {
                Place place = byId.get(placeId);
                if (place == null) {
                    continue;
                }
                double distance = Geo.meters(couple.getHomeLatitude(), couple.getHomeLongitude(), place.getLatitude(), place.getLongitude());
                if (distance > bestDistance) {
                    bestDistance = distance;
                    winner = place;
                }
            }
            if (winner != null) {
                farthest = new Farthest(winner.getId(), winner.getName(), Math.round(bestDistance));
            }
        }
        return new Stats(
                placeCounts.size(),
                matched.size(),
                regionCounts.size(),
                mostPlace,
                mostRegion,
                firsts.stream().limit(5).toList(),
                firsts.size(),
                farthest);
    }

    @Transactional
    public void applyCache(UUID photoId, GeocodeCache cache) {
        Photo photo = photos.findById(photoId).orElse(null);
        if (photo == null || photo.getPlaceId() == null || cache == null) {
            return;
        }
        Place place = places.findById(photo.getPlaceId()).orElse(null);
        if (place == null || place.getDeletedAt() != null || !"AUTO".equals(place.getSource())) {
            return;
        }
        if (place.getGeocodeCacheId() == null) {
            place.setGeocodeCacheId(cache.getId());
        }
        if (Geo.UNNAMED.equals(place.getName())) {
            String name = firstText(cache.getPlaceName(), cache.getAddress(), Geo.UNNAMED);
            place.setName(clip(name, 120));
        }
        if (place.getCountryCode() == null) {
            place.setCountryCode(upperCode(cache.getCountryCode()));
        }
        if (place.getCountryName() == null) {
            place.setCountryName(clip(cache.getCountryName(), 80));
        }
        if (place.getAdmin1() == null) {
            place.setAdmin1(clip(cache.getAdmin1(), 80));
        }
        if (place.getAdmin2() == null) {
            place.setAdmin2(clip(cache.getAdmin2(), 80));
        }
        if (place.getAddress() == null) {
            place.setAddress(clip(cache.getAddress(), 200));
        }
    }

    @Transactional
    public GeocodeCache store(GeocodeClient.GeocodeResult result, BigDecimal latitude, BigDecimal longitude) {
        BigDecimal latitudeKey = Geo.key(latitude);
        BigDecimal longitudeKey = Geo.key(longitude);
        try {
            return caches.saveAndFlush(GeocodeCache.create(
                    clip(result.provider(), 32),
                    latitudeKey,
                    longitudeKey,
                    upperCode(result.countryCode()),
                    clip(result.countryName(), 80),
                    clip(result.admin1(), 80),
                    clip(result.admin2(), 80),
                    clip(result.address(), 200),
                    clip(result.placeName(), 120),
                    result.rawJson()));
        } catch (DataIntegrityViolationException exception) {
            return caches.findByLatitudeKeyAndLongitudeKeyOrderByFetchedAtDesc(latitudeKey, longitudeKey, PageRequest.of(0, 1))
                    .stream()
                    .findFirst()
                    .orElseThrow();
        }
    }

    private void mergePlaces(Place source, Place target) {
        for (Photo photo : photos.findByCoupleIdAndPlaceIdAndDeletedAtIsNull(source.getCoupleId(), source.getId())) {
            photo.setPlaceId(target.getId());
        }
        for (MemoryPlace link : new ArrayList<>(memoryPlaces.findByPlaceId(source.getId()))) {
            boolean duplicated = memoryPlaces.findByMemoryIdOrderByPositionAsc(link.getMemoryId()).stream()
                    .anyMatch(other -> other.getPlaceId().equals(target.getId()) && !other.getId().equals(link.getId()));
            if (duplicated) {
                memoryPlaces.delete(link);
            } else {
                link.setPlaceId(target.getId());
            }
        }
        source.setMergedIntoPlaceId(target.getId());
        source.setDeletedAt(Instant.now());
        refresh(source.getId());
        refresh(target.getId());
    }

    private Place createAuto(UUID coupleId, BigDecimal latitude, BigDecimal longitude) {
        GeocodeCache cache = lookup(latitude, longitude);
        String name = cache == null ? Geo.UNNAMED : firstText(cache.getPlaceName(), cache.getAddress(), Geo.UNNAMED);
        Place place = Place.auto(coupleId, Geo.coordinate(latitude), Geo.coordinate(longitude), clip(name, 120));
        if (cache != null) {
            place.setGeocodeCacheId(cache.getId());
            place.setCountryCode(upperCode(cache.getCountryCode()));
            place.setCountryName(clip(cache.getCountryName(), 80));
            place.setAdmin1(clip(cache.getAdmin1(), 80));
            place.setAdmin2(clip(cache.getAdmin2(), 80));
            place.setAddress(clip(cache.getAddress(), 200));
        }
        return places.save(place);
    }

    private java.util.Optional<Place> nearest(UUID coupleId, BigDecimal latitude, BigDecimal longitude, int radius) {
        Place winner = null;
        double best = Double.MAX_VALUE;
        for (Place place : places.findByCoupleIdAndDeletedAtIsNullOrderByCreatedAtAsc(coupleId)) {
            double distance = Geo.meters(latitude, longitude, place.getLatitude(), place.getLongitude());
            if (distance <= radius && distance < best) {
                best = distance;
                winner = place;
            }
        }
        return java.util.Optional.ofNullable(winner);
    }

    private void refresh(UUID placeId) {
        if (placeId == null) {
            return;
        }
        Place place = places.findById(placeId).orElse(null);
        if (place == null) {
            return;
        }
        Set<LocalDate> dates = new HashSet<>();
        for (Photo photo : photos.findByCoupleIdAndPlaceIdAndDeletedAtIsNull(place.getCoupleId(), placeId)) {
            if (photo.getTakenOn() != null) {
                dates.add(photo.getTakenOn());
            }
        }
        for (MemoryPlace link : memoryPlaces.findByPlaceId(placeId)) {
            memories.findById(link.getMemoryId())
                    .filter(memory -> memory.getDeletedAt() == null)
                    .map(Memory::getMemoryDate)
                    .ifPresent(dates::add);
        }
        visits.deleteByPlaceId(placeId);
        visits.flush();
        for (LocalDate date : dates) {
            visits.save(new Visit(place.getCoupleId(), placeId, date));
        }
    }

    private void ensureGeocode(UUID photoId) {
        PhotoProcessingJob existing = jobs.findByPhotoId(photoId).stream()
                .filter(job -> "GEOCODE".equals(job.getJobType()))
                .findFirst()
                .orElse(null);
        if (existing == null) {
            jobs.save(PhotoProcessingJob.geocode(photoId, Instant.now()));
            return;
        }
        if ("DONE".equals(existing.getStatus()) || "FAILED".equals(existing.getStatus())) {
            existing.setStatus("PENDING");
            existing.setAttempts(0);
            existing.setAvailableAt(Instant.now());
            existing.setLastError(null);
            existing.setLockedAt(null);
        }
    }

    public GeocodeCache lookup(BigDecimal latitude, BigDecimal longitude) {
        return caches.findByLatitudeKeyAndLongitudeKeyOrderByFetchedAtDesc(Geo.key(latitude), Geo.key(longitude), PageRequest.of(0, 1))
                .stream()
                .findFirst()
                .orElse(null);
    }

    private boolean mentioned(UUID placeId) {
        if (!photos.findByPlaceIdAndDeletedAtIsNull(placeId).isEmpty()) {
            return true;
        }
        for (MemoryPlace link : memoryPlaces.findByPlaceId(placeId)) {
            if (memories.findById(link.getMemoryId()).filter(memory -> memory.getDeletedAt() == null).isPresent()) {
                return true;
            }
        }
        return false;
    }

    private UUID thumbnail(UUID placeId) {
        Photo chosen = null;
        for (Photo photo : photos.findByPlaceIdAndDeletedAtIsNull(placeId)) {
            if (photo.getThumbnailPath() == null) {
                continue;
            }
            if (chosen == null || newer(photo, chosen)) {
                chosen = photo;
            }
        }
        return chosen == null ? null : chosen.getId();
    }

    private static boolean newer(Photo candidate, Photo current) {
        if (candidate.getTakenOn() == null) {
            return false;
        }
        if (current.getTakenOn() == null || candidate.getTakenOn().isAfter(current.getTakenOn())) {
            return true;
        }
        return candidate.getTakenOn().equals(current.getTakenOn()) && candidate.getCreatedAt().isAfter(current.getCreatedAt());
    }

    private Place requireActive(UUID coupleId, UUID id) {
        Place place = places.findByIdAndCoupleId(id, coupleId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "장소를 찾을 수 없습니다."));
        if (place.getDeletedAt() != null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "장소를 찾을 수 없습니다.");
        }
        return place;
    }

    private static PlaceDetail toDetail(Place place, long visitCount, LocalDate first, LocalDate last, long photoCount) {
        return new PlaceDetail(
                place.getId(),
                place.getName(),
                place.getCountryCode(),
                place.getCountryName(),
                place.getAdmin1(),
                place.getAdmin2(),
                place.getAddress(),
                place.getLatitude(),
                place.getLongitude(),
                place.getSource(),
                visitCount,
                first,
                last,
                photoCount);
    }

    private NamedCount best(Map<UUID, Long> counts, Map<UUID, LocalDate> latest, java.util.function.BiFunction<UUID, Long, NamedCount> mapper) {
        NamedCount winner = null;
        long bestCount = -1;
        LocalDate bestDate = null;
        for (Map.Entry<UUID, Long> entry : counts.entrySet()) {
            LocalDate date = latest.get(entry.getKey());
            if (entry.getValue() > bestCount || (entry.getValue() == bestCount && date != null && (bestDate == null || date.isAfter(bestDate)))) {
                NamedCount mapped = mapper.apply(entry.getKey(), entry.getValue());
                if (mapped != null) {
                    winner = mapped;
                    bestCount = entry.getValue();
                    bestDate = date;
                }
            }
        }
        return winner;
    }

    private static String regionLabel(Place place) {
        if ("KR".equalsIgnoreCase(place.getCountryCode())) {
            return join(place.getAdmin1(), place.getAdmin2());
        }
        return join(place.getCountryName() == null ? place.getCountryCode() : place.getCountryName(), place.getAdmin1());
    }

    private static String join(String left, String right) {
        if (left == null || left.isBlank()) {
            return right;
        }
        if (right == null || right.isBlank()) {
            return left;
        }
        return left + " " + right;
    }

    private static String firstText(String preferred, String fallback, String unnamed) {
        String name = clip(preferred, 120);
        if (name != null) {
            return name;
        }
        name = clip(fallback, 120);
        return name == null ? unnamed : name;
    }

    private static String upperCode(String value) {
        String code = clip(value, 2);
        return code == null ? null : code.toUpperCase();
    }

    private static String emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private static String clip(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    public record Period(LocalDate from, LocalDate to) {
        public static Period parse(LocalDate from, LocalDate to, Integer year, Integer quarter, Integer month) {
            if (year != null && (year < 1900 || year > 9999)) {
                throw ApiException.validation("year", "연도를 확인해 주세요.");
            }
            if (year != null && month != null) {
                if (month < 1 || month > 12) {
                    throw ApiException.validation("month", "월을 확인해 주세요.");
                }
                LocalDate start = LocalDate.of(year, month, 1);
                return new Period(start, start.plusMonths(1).minusDays(1));
            }
            if (year != null && quarter != null) {
                if (quarter < 1 || quarter > 4) {
                    throw ApiException.validation("quarter", "분기를 확인해 주세요.");
                }
                LocalDate start = LocalDate.of(year, (quarter - 1) * 3 + 1, 1);
                return new Period(start, start.plusMonths(3).minusDays(1));
            }
            if (year != null) {
                return new Period(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31));
            }
            if (from == null && to == null) {
                return null;
            }
            if (from != null && to != null && to.isBefore(from)) {
                throw ApiException.validation("to", "끝 날짜는 시작 날짜 이후여야 합니다.");
            }
            return new Period(from, to);
        }

        public boolean includes(LocalDate date) {
            if (date == null) {
                return false;
            }
            if (from != null && date.isBefore(from)) {
                return false;
            }
            return to == null || !date.isAfter(to);
        }
    }

    public record PlaceRef(UUID id, String name) {
    }

    public record Marker(
            UUID id,
            String name,
            BigDecimal latitude,
            BigDecimal longitude,
            long visitCount,
            LocalDate lastVisitOn,
            UUID thumbnailPhotoId) {
    }

    public record PlaceDetail(
            UUID id,
            String name,
            String countryCode,
            String countryName,
            String admin1,
            String admin2,
            String address,
            BigDecimal latitude,
            BigDecimal longitude,
            String source,
            long visitCount,
            LocalDate firstVisitOn,
            LocalDate lastVisitOn,
            long photoCount) {
    }

    public record PlaceUpdate(
            String name,
            BigDecimal latitude,
            BigDecimal longitude,
            String address,
            String countryCode,
            String countryName,
            String admin1,
            String admin2) {
    }

    public record NamedCount(UUID id, String name, long visitCount) {
    }

    public record RegionCount(String countryCode, String admin1, String admin2, String label, long visitCount) {
    }

    public record FirstPlace(UUID id, String name, LocalDate firstVisitOn) {
    }

    public record Farthest(UUID placeId, String name, long distanceMeters) {
    }

    public record Stats(
            long placeCount,
            long visitCount,
            long regionCount,
            NamedCount mostVisitedPlace,
            RegionCount mostVisitedRegion,
            List<FirstPlace> firstPlaces,
            int firstPlaceCount,
            Farthest farthest) {
    }
}
