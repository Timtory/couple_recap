package com.ourmoments.photo;

import com.ourmoments.common.error.ApiException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class PhotoStorage {

    public static final long MAX_BYTES = 40L * 1024 * 1024;

    private final Path dataRoot;

    public PhotoStorage(@Value("${app.data-root:./data}") String dataRoot) {
        this.dataRoot = Path.of(dataRoot).toAbsolutePath().normalize();
    }

    public StoredFile writeOriginal(UUID coupleId, UUID photoId, InputStream input, LocalDate uploadedOn) throws IOException {
        Path temp = Files.createTempFile("ourmoments-", ".upload");
        boolean moved = false;
        try {
            MessageDigest digest = sha256();
            byte[] header = input.readNBytes(16);
            ImageKinds detected = ImageKinds.detect(header);
            long total = header.length;
            digest.update(header);
            try (OutputStream output = Files.newOutputStream(temp)) {
                output.write(header);
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) >= 0) {
                    total += read;
                    if (total > MAX_BYTES) {
                        throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "PAYLOAD_TOO_LARGE", "사진 한 장은 40MB까지 올릴 수 있습니다.");
                    }
                    digest.update(buffer, 0, read);
                    output.write(buffer, 0, read);
                }
            }
            String relative = "couples/" + coupleId + "/originals/"
                    + uploadedOn.getYear() + "/" + String.format("%02d", uploadedOn.getMonthValue()) + "/"
                    + photoId + detected.extension();
            Path target = resolve(relative);
            Files.createDirectories(target.getParent());
            Files.move(temp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            moved = true;
            return new StoredFile(detected, relative, total, HexFormat.of().formatHex(digest.digest()));
        } finally {
            if (!moved) {
                Files.deleteIfExists(temp);
            }
        }
    }

    public Path resolve(String relative) {
        Path target = dataRoot.resolve(relative).normalize();
        if (!target.startsWith(dataRoot)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PATH", "파일을 열 수 없습니다.");
        }
        return target;
    }

    public void deleteQuietly(String relative) {
        if (relative == null) {
            return;
        }
        try {
            Files.deleteIfExists(resolve(relative));
        } catch (IOException | ApiException ignored) {
            // 파기 재시도가 다음 주기에 다시 한다.
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    public record StoredFile(ImageKinds kind, String relativePath, long byteSize, String sha256) {
    }
}
