package com.ourmoments.memory;

import com.ourmoments.common.security.CurrentUser;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class MemoryController {

    private final CurrentUser currentUser;
    private final MemoryService memories;

    public MemoryController(CurrentUser currentUser, MemoryService memories) {
        this.currentUser = currentUser;
        this.memories = memories;
    }

    @GetMapping("/memories")
    public MemoryService.MemoryPage list(
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "30") int limit,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) UUID tagId) {
        return memories.list(currentUser, cursor, limit, from, to, tagId);
    }

    @PostMapping("/memories")
    public ResponseEntity<MemoryService.MemoryDetail> create(@RequestBody MemoryService.WriteRequest request) {
        return ResponseEntity.status(201).body(memories.create(currentUser, request));
    }

    @GetMapping("/memories/{id}")
    public MemoryService.MemoryDetail get(@PathVariable UUID id) {
        return memories.get(currentUser, id);
    }

    @PatchMapping("/memories/{id}")
    public MemoryService.MemoryDetail update(@PathVariable UUID id, @RequestBody MemoryService.WriteRequest request) {
        return memories.update(currentUser, id, request);
    }

    @DeleteMapping("/memories/{id}")
    public ResponseEntity<Void> hide(@PathVariable UUID id) {
        memories.hide(currentUser, id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/memories/{id}/photos")
    public ResponseEntity<Void> photos(@PathVariable UUID id, @RequestBody PhotoOrder request) {
        memories.replace(currentUser, id, request.photoIds(), request.coverPhotoId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/memories/{id}/likes")
    public ResponseEntity<Void> like(@PathVariable UUID id) {
        memories.like(currentUser, id, true);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/memories/{id}/likes")
    public ResponseEntity<Void> unlike(@PathVariable UUID id) {
        memories.like(currentUser, id, false);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/tags")
    public List<MemoryService.TagItem> tags() {
        return memories.tags(currentUser);
    }

    @GetMapping("/calendar")
    public MemoryService.Calendar calendar(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return memories.calendar(currentUser, from, to);
    }

    @GetMapping("/search")
    public MemoryService.SearchResult search(@RequestParam String q, @RequestParam(defaultValue = "20") int limit) {
        return memories.search(currentUser, q, limit);
    }

    public record PhotoOrder(List<UUID> photoIds, UUID coverPhotoId) {
    }
}
