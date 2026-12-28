package com.ourmoments.memory;

import com.ourmoments.common.error.ApiException;
import com.ourmoments.common.security.CurrentUser;
import com.ourmoments.couple.Couple;
import com.ourmoments.couple.CoupleService;
import com.ourmoments.photo.Photo;
import com.ourmoments.photo.PhotoService;
import com.ourmoments.place.PlaceService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MemoryService {

    private static final UUID MAX_ID = UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff");

    private final MemoryRepository memories;
    private final MemoryPhotoRepository links;
    private final MemoryLikeRepository likes;
    private final TagRepository tags;
    private final MemoryTagRepository memoryTags;
    private final PhotoService photos;
    private final PlaceService places;
    private final CoupleService couples;

    public MemoryService(
            MemoryRepository memories,
            MemoryPhotoRepository links,
            MemoryLikeRepository likes,
            TagRepository tags,
            MemoryTagRepository memoryTags,
            PhotoService photos,
            PlaceService places,
            CoupleService couples) {
        this.memories = memories;
        this.links = links;
        this.likes = likes;
        this.tags = tags;
        this.memoryTags = memoryTags;
        this.photos = photos;
        this.places = places;
        this.couples = couples;
    }

    @Transactional
    public MemoryDetail create(CurrentUser current, WriteRequest request) {
        Couple couple = couples.requireCouple(current);
        Memory memory = Memory.create(
                UUID.randomUUID(),
                couple.getId(),
                current.require().getId(),
                title(request.title()),
                body(request.body()),
                date(request.memoryDate()));
        memories.save(memory);
        replacePhotos(current, memory, request.photoIds(), request.coverPhotoId());
        replaceTags(couple.getId(), memory.getId(), request.tags());
        if (request.placeIds() != null) {
            places.replaceMemoryPlaces(couple.getId(), memory.getId(), request.placeIds());
        }
        return detail(memory, current.require().getId());
    }

    @Transactional(readOnly = true)
    public MemoryPage list(CurrentUser current, String cursor, int limit, LocalDate from, LocalDate to, UUID tagId) {
        Couple couple = couples.requireCouple(current);
        int bounded = Math.min(Math.max(limit, 1), 60);
        Cursor parsed = Cursor.parse(cursor);
        List<Memory> found = memories.before(couple.getId(), parsed.date(), parsed.id(), PageRequest.of(0, bounded + 20));
        List<Memory> filtered = new ArrayList<>();
        for (Memory memory : found) {
            if (from != null && memory.getMemoryDate().isBefore(from)) {
                continue;
            }
            if (to != null && !memory.getMemoryDate().isBefore(to)) {
                continue;
            }
            if (tagId != null && memoryTags.findByMemoryId(memory.getId()).stream().noneMatch(link -> link.getTagId().equals(tagId))) {
                continue;
            }
            filtered.add(memory);
            if (filtered.size() > bounded) {
                break;
            }
        }
        boolean more = filtered.size() > bounded;
        if (more) {
            filtered = filtered.subList(0, bounded);
        }
        String next = more && !filtered.isEmpty()
                ? filtered.get(filtered.size() - 1).getMemoryDate() + "|" + filtered.get(filtered.size() - 1).getId()
                : null;
        UUID userId = current.require().getId();
        return new MemoryPage(filtered.stream().map(memory -> card(memory, userId)).toList(), next);
    }

    @Transactional(readOnly = true)
    public MemoryDetail get(CurrentUser current, UUID id) {
        return detail(visible(current, id), current.require().getId());
    }

    @Transactional
    public MemoryDetail update(CurrentUser current, UUID id, WriteRequest request) {
        Memory memory = visible(current, id);
        if (request.title() != null) {
            memory.setTitle(title(request.title()));
        }
        if (request.body() != null) {
            memory.setBody(body(request.body()));
        }
        if (request.memoryDate() != null) {
            memory.setMemoryDate(request.memoryDate());
        }
        if (request.photoIds() != null) {
            replacePhotos(current, memory, request.photoIds(), request.coverPhotoId());
        } else if (request.coverPhotoId() != null) {
            ensureCover(memory, request.coverPhotoId());
        }
        if (request.tags() != null) {
            replaceTags(memory.getCoupleId(), memory.getId(), request.tags());
        }
        if (request.placeIds() != null) {
            places.replaceMemoryPlaces(memory.getCoupleId(), memory.getId(), request.placeIds());
        } else if (request.memoryDate() != null) {
            places.refreshMemory(memory.getId());
        }
        return detail(memory, current.require().getId());
    }

    @Transactional
    public void replace(CurrentUser current, UUID id, List<UUID> photoIds, UUID coverPhotoId) {
        Memory memory = visible(current, id);
        replacePhotos(current, memory, photoIds, coverPhotoId);
    }

    @Transactional
    public void hide(CurrentUser current, UUID id) {
        Memory memory = visible(current, id);
        memory.setDeletedAt(Instant.now());
        links.deleteByMemoryId(memory.getId());
        places.detachMemory(memory.getId());
    }

    @Transactional
    public void like(CurrentUser current, UUID id, boolean on) {
        Memory memory = visible(current, id);
        UUID userId = current.require().getId();
        if (on) {
            if (!likes.existsByMemoryIdAndUserId(memory.getId(), userId)) {
                likes.save(new MemoryLike(memory.getId(), userId));
            }
        } else {
            likes.deleteByMemoryIdAndUserId(memory.getId(), userId);
        }
    }

    @Transactional(readOnly = true)
    public List<TagItem> tags(CurrentUser current) {
        Couple couple = couples.requireCouple(current);
        return tags.findByCoupleIdOrderByNameAsc(couple.getId()).stream()
                .map(tag -> new TagItem(tag.getId(), tag.getName()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Calendar calendar(CurrentUser current, LocalDate from, LocalDate to) {
        if (from == null || to == null || !to.isAfter(from) || from.plusDays(100).isBefore(to)) {
            throw ApiException.validation("from", "달력 기간은 100일 이하여야 합니다.");
        }
        Couple couple = couples.requireCouple(current);
        List<Day> days = new ArrayList<>();
        for (Memory memory : memories.between(couple.getId(), from, to)) {
            Day existing = days.stream().filter(day -> day.date().equals(memory.getMemoryDate())).findFirst().orElse(null);
            UUID thumb = memory.getCoverPhotoId();
            if (thumb == null) {
                thumb = links.findByMemoryIdOrderByPositionAsc(memory.getId()).stream().map(MemoryPhoto::getPhotoId).findFirst().orElse(null);
            }
            if (existing == null) {
                days.add(new Day(memory.getMemoryDate(), 1, thumb));
            } else {
                days.remove(existing);
                days.add(new Day(existing.date(), existing.memoryCount() + 1, existing.thumbnailPhotoId() == null ? thumb : existing.thumbnailPhotoId()));
            }
        }
        return new Calendar(days);
    }

    @Transactional(readOnly = true)
    public SearchResult search(CurrentUser current, String q, int limit) {
        if (q == null || q.isBlank()) {
            throw ApiException.validation("q", "검색어를 입력해 주세요.");
        }
        String term = q.trim().replace("%", "").replace("_", "");
        if (term.isBlank()) {
            throw ApiException.validation("q", "검색어를 입력해 주세요.");
        }
        Couple couple = couples.requireCouple(current);
        int bounded = Math.min(Math.max(limit, 1), 50);
        UUID userId = current.require().getId();
        List<MemoryCard> memoryCards = memories.search(couple.getId(), term, PageRequest.of(0, bounded)).stream()
                .map(memory -> card(memory, userId))
                .toList();
        List<TagItem> tagItems = tags.exact(couple.getId(), term).stream().map(tag -> new TagItem(tag.getId(), tag.getName())).toList();
        return new SearchResult(memoryCards, photos.searchCaptions(current, term, bounded), tagItems, places.search(couple.getId(), term, bounded));
    }

    public long dateCount(UUID coupleId, LocalDate start, LocalDate end) {
        return memories.countDates(coupleId, start, end);
    }

    public UUID recentCover(UUID coupleId, LocalDate start, LocalDate end) {
        for (Memory memory : memories.coversInRange(coupleId, start, end)) {
            try {
                photos.visibleReady(coupleId, memory.getCoverPhotoId());
                return memory.getCoverPhotoId();
            } catch (ApiException ignored) {
                // 표지 사진이 숨겨졌으면 다음 추억을 본다.
            }
        }
        return null;
    }

    private void replacePhotos(CurrentUser current, Memory memory, List<UUID> photoIds, UUID coverPhotoId) {
        List<UUID> ids = photoIds == null ? List.of() : new ArrayList<>(new LinkedHashSet<>(photoIds));
        if (ids.size() > 30) {
            throw ApiException.validation("photoIds", "사진은 30장까지 연결할 수 있습니다.");
        }
        links.deleteAll(links.findByMemoryIdOrderByPositionAsc(memory.getId()));
        links.flush();
        int position = 0;
        for (UUID photoId : ids) {
            Photo photo = photos.visible(current, photoId);
            links.findByPhotoId(photo.getId()).ifPresent(existing -> {
                throw new ApiException(HttpStatus.CONFLICT, "PHOTO_ALREADY_LINKED", "이미 다른 추억에 연결된 사진입니다.");
            });
            links.save(new MemoryPhoto(memory.getId(), photo.getId(), position++));
        }
        if (coverPhotoId == null) {
            memory.setCoverPhotoId(ids.isEmpty() ? null : ids.get(0));
        } else if (!ids.contains(coverPhotoId)) {
            throw ApiException.validation("coverPhotoId", "표지는 이 추억의 사진이어야 합니다.");
        } else {
            memory.setCoverPhotoId(coverPhotoId);
        }
    }

    private void ensureCover(Memory memory, UUID coverPhotoId) {
        boolean linked = links.findByMemoryIdOrderByPositionAsc(memory.getId()).stream()
                .anyMatch(link -> link.getPhotoId().equals(coverPhotoId));
        if (!linked) {
            throw ApiException.validation("coverPhotoId", "표지는 이 추억의 사진이어야 합니다.");
        }
        memory.setCoverPhotoId(coverPhotoId);
    }

    private void replaceTags(UUID coupleId, UUID memoryId, List<String> names) {
        memoryTags.deleteByMemoryId(memoryId);
        if (names == null) {
            return;
        }
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        for (String name : names) {
            if (name == null || name.isBlank()) {
                continue;
            }
            String trimmed = name.trim();
            if (trimmed.length() > 30) {
                throw ApiException.validation("tags", "태그는 30자 이하여야 합니다.");
            }
            unique.add(trimmed);
        }
        if (unique.size() > 8) {
            throw ApiException.validation("tags", "태그는 8개까지입니다.");
        }
        for (String name : unique) {
            Tag tag = tags.findNamed(coupleId, name).orElseGet(() -> tags.save(new Tag(UUID.randomUUID(), coupleId, name)));
            memoryTags.save(new MemoryTag(memoryId, tag.getId()));
        }
    }

    private Memory visible(CurrentUser current, UUID id) {
        Couple couple = couples.requireCouple(current);
        Memory memory = memories.findByIdAndCoupleId(id, couple.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "추억을 찾을 수 없습니다."));
        if (memory.getDeletedAt() != null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "추억을 찾을 수 없습니다.");
        }
        return memory;
    }

    private MemoryDetail detail(Memory memory, UUID userId) {
        List<UUID> photoIds = links.findByMemoryIdOrderByPositionAsc(memory.getId()).stream().map(MemoryPhoto::getPhotoId).toList();
        List<String> tagNames = memoryTags.findByMemoryId(memory.getId()).stream()
                .map(link -> tags.findById(link.getTagId()).map(Tag::getName).orElse(null))
                .filter(name -> name != null)
                .toList();
        return new MemoryDetail(
                memory.getId(),
                memory.getTitle(),
                memory.getBody(),
                memory.getMemoryDate(),
                memory.getCoverPhotoId(),
                photoIds,
                tagNames,
                likes.countByMemoryId(memory.getId()),
                likes.existsByMemoryIdAndUserId(memory.getId(), userId),
                places.memoryPlaces(memory.getId()));
    }

    private MemoryCard card(Memory memory, UUID userId) {
        return new MemoryCard(
                memory.getId(),
                memory.getTitle(),
                memory.getMemoryDate(),
                memory.getCoverPhotoId(),
                likes.countByMemoryId(memory.getId()),
                likes.existsByMemoryIdAndUserId(memory.getId(), userId));
    }

    private static String title(String value) {
        if (value == null || value.isBlank() || value.trim().length() > 80) {
            throw ApiException.validation("title", "제목은 1자 이상 80자 이하여야 합니다.");
        }
        return value.trim();
    }

    private static String body(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > 4000) {
            throw ApiException.validation("body", "내용은 4000자 이하여야 합니다.");
        }
        return trimmed;
    }

    private static LocalDate date(LocalDate value) {
        if (value == null) {
            throw ApiException.validation("memoryDate", "날짜를 입력해 주세요.");
        }
        return value;
    }

    public record WriteRequest(String title, String body, LocalDate memoryDate, List<UUID> photoIds, UUID coverPhotoId, List<String> tags, List<UUID> placeIds) {
    }

    public record MemoryCard(UUID id, String title, LocalDate memoryDate, UUID coverPhotoId, long likeCount, boolean likedByMe) {
    }

    public record MemoryDetail(
            UUID id,
            String title,
            String body,
            LocalDate memoryDate,
            UUID coverPhotoId,
            List<UUID> photoIds,
            List<String> tags,
            long likeCount,
            boolean likedByMe,
            List<PlaceService.PlaceRef> places) {
    }

    public record MemoryPage(List<MemoryCard> items, String nextCursor) {
    }

    public record TagItem(UUID id, String name) {
    }

    public record Day(LocalDate date, int memoryCount, UUID thumbnailPhotoId) {
    }

    public record Calendar(List<Day> days) {
    }

    public record SearchResult(
            List<MemoryCard> memories,
            List<com.ourmoments.photo.PhotoService.PhotoCard> photos,
            List<TagItem> tags,
            List<PlaceService.PlaceRef> places) {
    }

    private record Cursor(LocalDate date, UUID id) {
        static Cursor parse(String raw) {
            if (raw == null || raw.isBlank()) {
                return new Cursor(LocalDate.of(9999, 12, 31), MAX_ID);
            }
            String[] parts = raw.split("\\|", 2);
            if (parts.length != 2) {
                throw ApiException.validation("cursor", "목록 위치가 올바르지 않습니다.");
            }
            return new Cursor(LocalDate.parse(parts[0]), UUID.fromString(parts[1]));
        }
    }
}
