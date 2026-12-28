package com.ourmoments.place;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.ourmoments.photo.PhotoProcessor;
import com.ourmoments.support.SharedPostgres;
import jakarta.servlet.http.Cookie;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(Phase3FlowTest.FixedClock.class)
class Phase3FlowTest {

    private static final Path DATA_ROOT = Path.of("C:/epg/ourmoments-files-test");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", SharedPostgres::jdbcUrl);
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
        registry.add("app.photo-worker-enabled", () -> "false");
        registry.add("app.data-root", () -> DATA_ROOT.toString());
    }

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PhotoProcessor processor;

    @Autowired
    GeocodeWorker geocoder;

    @BeforeEach
    void clean() {
        jdbc.execute("""
                TRUNCATE TABLE
                    recaps, daily_memory_picks, monthly_highlights, memory_tags, memory_likes, photo_likes,
                    memory_photos, memory_places, tags, memories, visits, photo_processing_jobs, photo_metadata, photos,
                    places, geocode_cache,
                    spring_session_attributes, spring_session, anniversaries, couple_invitations,
                    couple_members, couples, users
                """);
    }

    @Test
    void sameDaySamePlaceIsOneVisitAndUploadSurvivesMissingGeocoder() throws Exception {
        Cookie session = couple("mina");
        mockMvc.perform(get("/api/v1/couples/current").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placeGroupRadiusMeters").value(100));

        String first = upload(session, jpeg(0x112233), "2026-06-01", "37.5000", "127.0000");
        assertNotNull(jdbc.queryForObject("select place_id from photos where id = ?", UUID.class, UUID.fromString(first)));
        ready(first);
        String second = upload(session, jpeg(0x445566), "2026-06-01", "37.5001", "127.0000");
        ready(second);

        mockMvc.perform(get("/api/v1/places").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].visitCount").value(1))
                .andExpect(jsonPath("$[0].name").value("이름 없는 장소"));
        assertEquals(1, visits());
        assertEquals("READY", statusOf(first));
        assertEquals("DONE", jobStatus(first));

        String placeId = JsonPath.read(
                mockMvc.perform(get("/api/v1/places").cookie(session)).andReturn().getResponse().getContentAsString(),
                "$[0].id");
        mockMvc.perform(post("/api/v1/memories")
                        .cookie(session)
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"사진 없는 날","memoryDate":"2026-06-02","placeIds":["%s"]}
                                """.formatted(placeId)))
                .andExpect(status().isCreated());
        assertEquals(2, visits());

        mockMvc.perform(delete("/api/v1/photos/" + first).cookie(session).with(SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/photos/" + second).cookie(session).with(SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isNoContent());
        assertEquals(1, visits());

        mockMvc.perform(get("/api/v1/place-stats").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.visitCount").value(1))
                .andExpect(jsonPath("$.farthest").value(nullValue()));
    }

    @Test
    void radiusChangeWaitsForRegroupAndHomeEnablesFarthest() throws Exception {
        Cookie session = couple("nari");
        String near = upload(session, jpeg(0x010101), "2026-07-01", "37.5000", "127.0000");
        ready(near);
        String far = upload(session, jpeg(0x020202), "2026-07-01", "37.5015", "127.0000");
        ready(far);
        mockMvc.perform(get("/api/v1/places").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(patch("/api/v1/couples/current")
                        .cookie(session)
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"placeGroupRadiusMeters\":400}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placeGroupRadiusMeters").value(400));
        mockMvc.perform(get("/api/v1/places").cookie(session))
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(post("/api/v1/places/regroup")
                        .cookie(session)
                        .with(SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/places").cookie(session))
                .andExpect(jsonPath("$.length()").value(1));
        assertEquals(1, visits());

        String placeId = JsonPath.read(
                mockMvc.perform(get("/api/v1/places").cookie(session)).andReturn().getResponse().getContentAsString(),
                "$[0].id");
        mockMvc.perform(patch("/api/v1/places/" + placeId)
                        .cookie(session)
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"countryCode\":\"KR\",\"admin1\":\"서울\",\"admin2\":\"마포\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/couples/current")
                        .cookie(session)
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"homeLatitude\":37.0,\"homeLongitude\":127.0,\"homeLabel\":\"집\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/place-stats").cookie(session))
                .andExpect(jsonPath("$.regionCount").value(1))
                .andExpect(jsonPath("$.farthest.distanceMeters").value(greaterThan(1000)))
                .andExpect(jsonPath("$.firstPlaces.length()").value(1));
    }

    @Test
    void overseasRegionIgnoresDistrictAndOtherCoupleIsHidden() throws Exception {
        Cookie session = couple("yuna");
        String seoul = upload(session, jpeg(0x030303), "2026-08-01", "37.50", "127.00");
        ready(seoul);
        String tokyo = upload(session, jpeg(0x040404), "2026-08-02", "35.68", "139.76");
        ready(tokyo);
        String body = mockMvc.perform(get("/api/v1/places").cookie(session)).andReturn().getResponse().getContentAsString();
        String first = JsonPath.read(body, "$[0].id");
        String second = JsonPath.read(body, "$[1].id");
        patchRegion(session, first, "KR", "서울", "마포");
        patchRegion(session, second, "JP", "도쿄", "신주쿠");
        mockMvc.perform(get("/api/v1/place-stats").cookie(session))
                .andExpect(jsonPath("$.regionCount").value(2))
                .andExpect(jsonPath("$.placeCount").value(2));

        UUID otherCouple = UUID.randomUUID();
        UUID otherPlace = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO couples (id, timezone, created_at, updated_at) VALUES (?, 'Asia/Seoul', now(), now())",
                otherCouple);
        jdbc.update(
                """
                INSERT INTO places (id, couple_id, name, latitude, longitude, source, created_at)
                VALUES (?, ?, '비밀', 37.1, 127.1, 'MANUAL', now())
                """,
                otherPlace, otherCouple);
        mockMvc.perform(get("/api/v1/places/" + otherPlace).cookie(session))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/map/config").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.domesticProvider").value("KAKAO"))
                .andExpect(jsonPath("$.overseasProvider").value("MAPLIBRE"))
                .andExpect(jsonPath("$.geocoderConfigured").value(false))
                .andExpect(jsonPath("$.kakaoAppKey").value(nullValue()));
    }

    private void patchRegion(Cookie session, String placeId, String country, String admin1, String admin2) throws Exception {
        mockMvc.perform(patch("/api/v1/places/" + placeId)
                        .cookie(session)
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"countryCode":"%s","admin1":"%s","admin2":"%s"}
                                """.formatted(country, admin1, admin2)))
                .andExpect(status().isOk());
    }

    private Cookie couple(String loginId) throws Exception {
        MvcResult first = mockMvc.perform(post("/api/v1/auth/signup")
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"loginId":"%s","password":"password1","displayName":"하나"}
                                """.formatted(loginId)))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie session = first.getResponse().getCookie("OURMOMENTS_SESSION");
        mockMvc.perform(post("/api/v1/couples")
                        .cookie(session)
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"우리\",\"relationshipStartedOn\":\"2026-01-01\",\"nickname\":\"하늘\"}"))
                .andExpect(status().isOk());
        return session;
    }

    private String upload(Cookie session, byte[] bytes, String takenOn, String latitude, String longitude) throws Exception {
        MvcResult result = mockMvc.perform(multipart("/api/v1/photos")
                        .file(new MockMultipartFile("file", "moment.jpg", "image/jpeg", bytes))
                        .param("takenOn", takenOn)
                        .param("latitude", latitude)
                        .param("longitude", longitude)
                        .cookie(session)
                        .with(SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private void ready(String photoId) {
        assertTrue(processor.processNext());
        assertEquals("READY", statusOf(photoId));
        assertNotEquals("FAILED", statusOf(photoId));
        assertTrue(geocoder.processNext());
    }

    private String statusOf(String photoId) {
        return jdbc.queryForObject("select status from photos where id = ?", String.class, UUID.fromString(photoId));
    }

    private String jobStatus(String photoId) {
        return jdbc.queryForObject(
                "select status from photo_processing_jobs where photo_id = ? and job_type = 'GEOCODE'",
                String.class,
                UUID.fromString(photoId));
    }

    private int visits() {
        Integer count = jdbc.queryForObject("select count(*) from visits", Integer.class);
        return count == null ? 0 : count;
    }

    private static byte[] jpeg(int rgb) throws Exception {
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                image.setRGB(x, y, rgb);
            }
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", output);
        return output.toByteArray();
    }

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.parse("2026-12-06T00:00:00Z"), ZoneOffset.UTC);
        }
    }
}
