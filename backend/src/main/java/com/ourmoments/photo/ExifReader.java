package com.ourmoments.photo;

import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.Directory;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.drew.metadata.exif.ExifSubIFDDirectory;
import com.drew.metadata.exif.GpsDirectory;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

public final class ExifReader {

    private static final DateTimeFormatter EXIF_TIME = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss");

    private ExifReader() {
    }

    public static Snapshot read(Path path) {
        try {
            Metadata metadata = ImageMetadataReader.readMetadata(path.toFile());
            ExifSubIFDDirectory sub = metadata.getFirstDirectoryOfType(ExifSubIFDDirectory.class);
            ExifIFD0Directory ifd0 = metadata.getFirstDirectoryOfType(ExifIFD0Directory.class);
            GpsDirectory gps = metadata.getFirstDirectoryOfType(GpsDirectory.class);
            LocalDateTime takenAt = parseWallClock(sub == null ? null : sub.getString(ExifSubIFDDirectory.TAG_DATETIME_ORIGINAL));
            if (takenAt == null && sub != null) {
                takenAt = parseWallClock(sub.getString(ExifSubIFDDirectory.TAG_DATETIME_DIGITIZED));
            }
            Integer orientation = ifd0 == null ? null : ifd0.getInteger(ExifIFD0Directory.TAG_ORIENTATION);
            String make = ifd0 == null ? null : ifd0.getString(ExifIFD0Directory.TAG_MAKE);
            String model = ifd0 == null ? null : ifd0.getString(ExifIFD0Directory.TAG_MODEL);
            BigDecimal latitude = null;
            BigDecimal longitude = null;
            if (gps != null && gps.getGeoLocation() != null && !gps.getGeoLocation().isZero()) {
                latitude = BigDecimal.valueOf(gps.getGeoLocation().getLatitude()).setScale(7, RoundingMode.HALF_UP);
                longitude = BigDecimal.valueOf(gps.getGeoLocation().getLongitude()).setScale(7, RoundingMode.HALF_UP);
            }
            return new Snapshot(takenAt, orientation, trim(make), trim(model), latitude, longitude, summary(metadata));
        } catch (Exception exception) {
            return Snapshot.empty();
        }
    }

    private static LocalDateTime parseWallClock(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(raw.trim(), EXIF_TIME);
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    private static String summary(Metadata metadata) {
        StringBuilder builder = new StringBuilder();
        for (Directory directory : metadata.getDirectories()) {
            if (directory instanceof GpsDirectory) {
                continue;
            }
            directory.getTags().forEach(tag -> {
                if (builder.length() > 3500 || tag.getTagName().toUpperCase().contains("GPS")) {
                    return;
                }
                builder.append(tag.getTagName()).append('=').append(tag.getDescription()).append('\n');
            });
        }
        return builder.isEmpty() ? null : builder.toString();
    }

    private static String trim(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed.substring(0, Math.min(trimmed.length(), 80));
    }

    public record Snapshot(
            LocalDateTime takenAt,
            Integer orientation,
            String cameraMake,
            String cameraModel,
            BigDecimal latitude,
            BigDecimal longitude,
            String exifJson) {

        static Snapshot empty() {
            return new Snapshot(null, null, null, null, null, null, null);
        }
    }
}
