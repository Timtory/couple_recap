package com.ourmoments.photo;

import com.ourmoments.common.error.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

public enum ImageKinds {
    JPEG("image/jpeg", ".jpg", MediaType.IMAGE_JPEG),
    PNG("image/png", ".png", MediaType.IMAGE_PNG),
    WEBP("image/webp", ".webp", MediaType.parseMediaType("image/webp")),
    HEIC("image/heic", ".heic", MediaType.parseMediaType("image/heic"));

    private final String mimeType;
    private final String extension;
    private final MediaType mediaType;

    ImageKinds(String mimeType, String extension, MediaType mediaType) {
        this.mimeType = mimeType;
        this.extension = extension;
        this.mediaType = mediaType;
    }

    public String mimeType() {
        return mimeType;
    }

    public String extension() {
        return extension;
    }

    public MediaType mediaType() {
        return mediaType;
    }

    public static ImageKinds detect(byte[] header) {
        if (header.length >= 3 && (header[0] & 0xFF) == 0xFF && (header[1] & 0xFF) == 0xD8 && (header[2] & 0xFF) == 0xFF) {
            return JPEG;
        }
        if (header.length >= 8 && header[0] == (byte) 0x89 && header[1] == 0x50 && header[2] == 0x4E && header[3] == 0x47) {
            return PNG;
        }
        if (header.length >= 12 && header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
                && header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P') {
            return WEBP;
        }
        if (header.length >= 12 && header[4] == 'f' && header[5] == 't' && header[6] == 'y' && header[7] == 'p') {
            String brand = new String(header, 8, 4);
            if (brand.equals("heic") || brand.equals("heix") || brand.equals("heif") || brand.equals("mif1") || brand.equals("msf1")) {
                return HEIC;
            }
        }
        throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA", "JPEG, PNG, WEBP, HEIC만 올릴 수 있습니다.");
    }
}
