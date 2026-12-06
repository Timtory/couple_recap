package com.ourmoments.photo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "photo_metadata")
public class PhotoMetadata {

    @Id
    private UUID photoId;

    private LocalDateTime takenAtLocal;

    @Column(nullable = false, length = 16)
    private String takenSource;

    private BigDecimal gpsLatitude;

    private BigDecimal gpsLongitude;

    @Column(nullable = false, length = 16)
    private String gpsSource;

    @Column(name = "altitude_m")
    private BigDecimal altitudeM;

    @Column(length = 80)
    private String cameraMake;

    @Column(length = 80)
    private String cameraModel;

    private Integer orientation;

    private Integer width;

    private Integer height;

    @Column(length = 4000)
    private String exifJson;

    protected PhotoMetadata() {
    }

    public static PhotoMetadata empty(UUID photoId) {
        PhotoMetadata metadata = new PhotoMetadata();
        metadata.photoId = photoId;
        metadata.takenSource = "NONE";
        metadata.gpsSource = "NONE";
        return metadata;
    }

    public UUID getPhotoId() {
        return photoId;
    }

    public LocalDateTime getTakenAtLocal() {
        return takenAtLocal;
    }

    public void setTakenAtLocal(LocalDateTime takenAtLocal) {
        this.takenAtLocal = takenAtLocal;
    }

    public String getTakenSource() {
        return takenSource;
    }

    public void setTakenSource(String takenSource) {
        this.takenSource = takenSource;
    }

    public BigDecimal getGpsLatitude() {
        return gpsLatitude;
    }

    public void setGpsLatitude(BigDecimal gpsLatitude) {
        this.gpsLatitude = gpsLatitude;
    }

    public BigDecimal getGpsLongitude() {
        return gpsLongitude;
    }

    public void setGpsLongitude(BigDecimal gpsLongitude) {
        this.gpsLongitude = gpsLongitude;
    }

    public String getGpsSource() {
        return gpsSource;
    }

    public void setGpsSource(String gpsSource) {
        this.gpsSource = gpsSource;
    }

    public String getCameraMake() {
        return cameraMake;
    }

    public void setCameraMake(String cameraMake) {
        this.cameraMake = cameraMake;
    }

    public String getCameraModel() {
        return cameraModel;
    }

    public void setCameraModel(String cameraModel) {
        this.cameraModel = cameraModel;
    }

    public Integer getOrientation() {
        return orientation;
    }

    public void setOrientation(Integer orientation) {
        this.orientation = orientation;
    }

    public Integer getWidth() {
        return width;
    }

    public void setWidth(Integer width) {
        this.width = width;
    }

    public Integer getHeight() {
        return height;
    }

    public void setHeight(Integer height) {
        this.height = height;
    }

    public void setExifJson(String exifJson) {
        this.exifJson = exifJson;
    }
}
