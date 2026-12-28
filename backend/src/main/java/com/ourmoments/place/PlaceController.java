package com.ourmoments.place;

import com.ourmoments.common.security.CurrentUser;
import com.ourmoments.photo.PhotoService;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class PlaceController {

    private final CurrentUser currentUser;
    private final PlaceService places;
    private final PhotoService photos;
    private final GeocodeClient geocoder;
    private final String kakaoAppKey;
    private final String maplibreStyleUrl;

    public PlaceController(
            CurrentUser currentUser,
            PlaceService places,
            PhotoService photos,
            GeocodeClient geocoder,
            @Value("${app.kakao-map-app-key:}") String kakaoAppKey,
            @Value("${app.maplibre-style-url:https://tiles.openfreemap.org/styles/liberty}") String maplibreStyleUrl) {
        this.currentUser = currentUser;
        this.places = places;
        this.photos = photos;
        this.geocoder = geocoder;
        this.kakaoAppKey = kakaoAppKey;
        this.maplibreStyleUrl = maplibreStyleUrl;
    }

    @GetMapping("/map/config")
    public MapConfig config() {
        String key = kakaoAppKey == null || kakaoAppKey.isBlank() ? null : kakaoAppKey;
        return new MapConfig(
                "KAKAO",
                "MAPLIBRE",
                key,
                maplibreStyleUrl,
                "© OpenFreeMap © OpenStreetMap",
                "지도 타일은 브라우저에서 해당 제공자에게 직접 요청되며, 보고 있는 영역이 전달됩니다.",
                "국내 장소만 있으면 카카오맵을 쓰고, 해외 장소가 있거나 카카오 키가 없으면 MapLibre를 씁니다. 장소 이름은 역지오코딩 키를 연결하기 전까지 비어 있을 수 있습니다.",
                geocoder.configured(),
                new Bounds(33.0, 124.5, 38.9, 132.0));
    }

    @GetMapping("/places")
    public java.util.List<PlaceService.Marker> list(
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer quarter,
            @RequestParam(required = false) Integer month) {
        return places.markers(currentUser, PlaceService.Period.parse(from, to, year, quarter, month));
    }

    @PostMapping("/places/merge")
    public void merge(@RequestBody MergeRequest request) {
        places.merge(currentUser, request.sourceId(), request.targetId());
    }

    @PostMapping("/places/regroup")
    public void regroup() {
        places.regroup(currentUser);
    }

    @GetMapping("/places/{id}")
    public PlaceService.PlaceDetail detail(@PathVariable UUID id) {
        return places.detail(currentUser, id);
    }

    @GetMapping("/places/{id}/photos")
    public PhotoService.PhotoPage photos(
            @PathVariable UUID id,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "30") int limit) {
        places.detail(currentUser, id);
        return photos.listByPlace(currentUser, id, cursor, limit);
    }

    @PatchMapping("/places/{id}")
    public PlaceService.PlaceDetail update(@PathVariable UUID id, @RequestBody PlaceService.PlaceUpdate request) {
        return places.update(currentUser, id, request);
    }

    @GetMapping("/place-stats")
    public PlaceService.Stats stats(
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer quarter,
            @RequestParam(required = false) Integer month) {
        return places.stats(currentUser, PlaceService.Period.parse(from, to, year, quarter, month));
    }

    public record MergeRequest(UUID sourceId, UUID targetId) {
    }

    public record MapConfig(
            String domesticProvider,
            String overseasProvider,
            String kakaoAppKey,
            String maplibreStyleUrl,
            String attribution,
            String tileNotice,
            String qualityNote,
            boolean geocoderConfigured,
            Bounds koreaBounds) {
    }

    public record Bounds(double south, double west, double north, double east) {
    }
}
