package com.ourmoments.couple;

import com.ourmoments.auth.AuthService;
import com.ourmoments.common.security.CurrentUser;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/couples")
public class CoupleController {

    private final CoupleService coupleService;
    private final AuthService authService;
    private final ProfileImageService images;
    private final CurrentUser currentUser;

    public CoupleController(
            CoupleService coupleService,
            AuthService authService,
            ProfileImageService images,
            CurrentUser currentUser) {
        this.coupleService = coupleService;
        this.authService = authService;
        this.images = images;
        this.currentUser = currentUser;
    }

    @PostMapping
    public CoupleService.CoupleResponse create(@RequestBody CoupleService.CreateCoupleRequest request) {
        return coupleService.create(currentUser, request);
    }

    @GetMapping("/current")
    public CoupleService.CoupleResponse current() {
        return coupleService.current(currentUser);
    }

    @PatchMapping("/current")
    public CoupleService.CoupleResponse update(@RequestBody CoupleService.UpdateCoupleRequest request) {
        return coupleService.update(currentUser, request);
    }

    @PostMapping("/current/profile-image")
    public ResponseEntity<Void> uploadImage(@RequestPart("file") MultipartFile file) {
        images.save(currentUser, file);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/current/profile-image")
    public ResponseEntity<org.springframework.core.io.Resource> profileImage() {
        ProfileImageService.StoredImage image = images.load(currentUser);
        return ResponseEntity.ok()
                .contentType(image.mediaType())
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(image.resource());
    }

    @PostMapping("/current/invitations")
    public AuthService.IssuedInvitation invite() {
        return authService.invite(currentUser);
    }

    @DeleteMapping("/current/invitations/{id}")
    public ResponseEntity<Void> revoke(@PathVariable UUID id) {
        authService.revokeInvitation(currentUser, id);
        return ResponseEntity.noContent().build();
    }
}
