package com.ourmoments.recap;

import com.ourmoments.common.security.CurrentUser;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class RecapController {

    private final CurrentUser currentUser;
    private final RecapService recaps;

    public RecapController(CurrentUser currentUser, RecapService recaps) {
        this.currentUser = currentUser;
        this.recaps = recaps;
    }

    @GetMapping("/recaps")
    public RecapService.Archive archive() {
        return recaps.archive(currentUser);
    }

    @GetMapping("/recaps/next")
    public RecapService.NextRecap next() {
        return recaps.next(currentUser);
    }

    @GetMapping("/recaps/{id}")
    public RecapService.RecapDetail detail(@PathVariable UUID id) {
        return recaps.detail(currentUser, id);
    }

    @PostMapping("/recaps/{id}/regenerate")
    public RecapService.RecapDetail regenerate(@PathVariable UUID id) {
        return recaps.regenerate(currentUser, id);
    }

    @GetMapping("/recaps/{id}/versions")
    public List<RecapService.ArchiveItem> versions(@PathVariable UUID id) {
        return recaps.versions(currentUser, id);
    }

    @GetMapping("/recap-policy")
    public RecapService.Policy policy() {
        return recaps.policy(currentUser);
    }

    @PutMapping("/recap-policy")
    public RecapService.Policy updatePolicy(@RequestBody RecapService.PolicyUpdate request) {
        return recaps.updatePolicy(currentUser, request);
    }

    @GetMapping("/recap-audio")
    public ResponseEntity<Resource> audio() {
        RecapService.StoredAudio stored = recaps.audio(currentUser);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(stored.mimeType()))
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .body(stored.resource());
    }

    @PostMapping(path = "/recap-audio", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public void saveAudio(
            @RequestPart("file") MultipartFile file,
            @RequestParam(defaultValue = "false") boolean licenseConfirmed) {
        recaps.saveAudio(currentUser, file, licenseConfirmed);
    }

    @DeleteMapping("/recap-audio")
    public ResponseEntity<Void> deleteAudio() {
        recaps.deleteAudio(currentUser);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(RecapLockedException.class)
    public ResponseEntity<Map<String, Object>> locked(RecapLockedException exception) {
        return ResponseEntity.status(HttpStatus.LOCKED)
                .body(Map.of(
                        "code", "RECAP_LOCKED",
                        "message", exception.getMessage(),
                        "fields", List.of(),
                        "publishOn", exception.getPublishOn().toString()));
    }
}
