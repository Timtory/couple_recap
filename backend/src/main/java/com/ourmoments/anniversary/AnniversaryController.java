package com.ourmoments.anniversary;

import com.ourmoments.common.security.CurrentUser;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/anniversaries")
public class AnniversaryController {

    private final AnniversaryService anniversaryService;
    private final CurrentUser currentUser;

    public AnniversaryController(AnniversaryService anniversaryService, CurrentUser currentUser) {
        this.anniversaryService = anniversaryService;
        this.currentUser = currentUser;
    }

    @GetMapping
    public List<AnniversaryService.AnniversaryResponse> list() {
        return anniversaryService.list(currentUser);
    }

    @GetMapping("/upcoming")
    public List<AnniversaryService.UpcomingResponse> upcoming(@RequestParam(defaultValue = "5") int limit) {
        return anniversaryService.upcoming(currentUser, limit);
    }

    @PostMapping
    public AnniversaryService.AnniversaryResponse create(@RequestBody AnniversaryService.AnniversaryRequest request) {
        return anniversaryService.create(currentUser, request);
    }

    @PatchMapping("/{id}")
    public AnniversaryService.AnniversaryResponse update(
            @PathVariable UUID id,
            @RequestBody AnniversaryService.AnniversaryRequest request) {
        return anniversaryService.update(currentUser, id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        anniversaryService.delete(currentUser, id);
        return ResponseEntity.noContent().build();
    }
}
