package com.ourmoments.couple;

import com.ourmoments.common.error.ApiException;
import com.ourmoments.common.security.CurrentUser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ProfileImageService {

    private final CoupleService couples;
    private final CoupleRepository coupleRepository;
    private final Path dataRoot;

    public ProfileImageService(
            CoupleService couples,
            CoupleRepository coupleRepository,
            @Value("${app.data-root:./data}") String dataRoot) {
        this.couples = couples;
        this.coupleRepository = coupleRepository;
        this.dataRoot = Path.of(dataRoot).toAbsolutePath().normalize();
    }

    @Transactional
    public void save(CurrentUser current, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.validation("file", "이미지를 선택해 주세요.");
        }
        ImageKind kind = detect(file);
        Couple couple = couples.requireCouple(current);
        String relative = "couples/" + couple.getId() + "/profile/" + UUID.randomUUID() + kind.extension;
        Path target = resolve(relative);
        try {
            Files.createDirectories(target.getParent());
            file.transferTo(target);
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "이미지를 저장하지 못했습니다.");
        }
        String previous = couple.getProfileImagePath();
        couple.setProfileImagePath(relative);
        coupleRepository.save(couple);
        deleteQuietly(previous);
    }

    @Transactional(readOnly = true)
    public StoredImage load(CurrentUser current) {
        Couple couple = couples.requireCouple(current);
        if (couple.getProfileImagePath() == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "프로필 이미지가 없습니다.");
        }
        Path path = resolve(couple.getProfileImagePath());
        if (!Files.isRegularFile(path)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "프로필 이미지가 없습니다.");
        }
        ImageKind kind = kindFromName(path.getFileName().toString());
        return new StoredImage(new FileSystemResource(path), kind.mediaType);
    }

    private Path resolve(String relative) {
        Path target = dataRoot.resolve(relative).normalize();
        if (!target.startsWith(dataRoot)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PATH", "파일을 열 수 없습니다.");
        }
        return target;
    }

    private void deleteQuietly(String relative) {
        if (relative == null) {
            return;
        }
        try {
            Files.deleteIfExists(resolve(relative));
        } catch (IOException | ApiException ignored) {
            // 이전 파일 정리 실패가 새 이미지 저장을 되돌리지는 않는다.
        }
    }

    private static ImageKind detect(MultipartFile file) {
        try (InputStream input = file.getInputStream()) {
            byte[] header = input.readNBytes(16);
            if (header.length >= 3 && (header[0] & 0xFF) == 0xFF && (header[1] & 0xFF) == 0xD8 && (header[2] & 0xFF) == 0xFF) {
                return ImageKind.JPEG;
            }
            if (header.length >= 8
                    && header[0] == (byte) 0x89 && header[1] == 0x50 && header[2] == 0x4E && header[3] == 0x47) {
                return ImageKind.PNG;
            }
            if (header.length >= 12
                    && header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
                    && header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P') {
                return ImageKind.WEBP;
            }
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "이미지를 읽지 못했습니다.");
        }
        throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA", "JPEG, PNG, WEBP만 올릴 수 있습니다.");
    }

    private static ImageKind kindFromName(String name) {
        if (name.endsWith(".png")) {
            return ImageKind.PNG;
        }
        if (name.endsWith(".webp")) {
            return ImageKind.WEBP;
        }
        return ImageKind.JPEG;
    }

    public record StoredImage(Resource resource, MediaType mediaType) {
    }

    private enum ImageKind {
        JPEG(".jpg", MediaType.IMAGE_JPEG),
        PNG(".png", MediaType.IMAGE_PNG),
        WEBP(".webp", MediaType.parseMediaType("image/webp"));

        private final String extension;
        private final MediaType mediaType;

        ImageKind(String extension, MediaType mediaType) {
            this.extension = extension;
            this.mediaType = mediaType;
        }
    }
}
