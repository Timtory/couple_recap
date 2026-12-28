package com.ourmoments.recap;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.ourmoments.photo.PhotoProcessor;
import com.ourmoments.place.GeocodeWorker;
import com.ourmoments.support.SharedPostgres;
import jakarta.servlet.http.Cookie;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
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
@Import(Phase5FlowTest.MutableClockConfig.class)
class Phase5FlowTest {

    private static final Path DATA_ROOT = Path.of("C:/epg/ourmoments-files-test");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", SharedPostgres::jdbcUrl);
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
        registry.add("app.photo-worker-enabled", () -> "false");
        registry.add("app.recap-scheduler-enabled", () -> "false");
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
        MutableClockConfig.INSTANT.set(Instant.parse("2026-04-01T00:00:00Z"));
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
    void quarterIncludesLastDayAndKeepsSnapshotAfterLaterPhoto() throws Exception {
        Cookie session = couple("mina", "2026-01-01");
        ready(upload(session, jpeg(0x112233), "2026-03-31", "37.5000", "127.0000"));
        ready(upload(session, jpeg(0x445566), "2026-04-01", "37.6000", "127.1000"));
        memory(session, "2026-03-31");

        MvcResult archive = mockMvc.perform(get("/api/v1/recaps").cookie(session))
                .andExpect(status().isOk())
                .andReturn();
        String q1 = findItem(archive, "QUARTERLY", 1);
        mockMvc.perform(get("/api/v1/recaps/" + q1).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.snapshot.counts.photos").value(1))
                .andExpect(jsonPath("$.snapshot.counts.memoryDays").value(1))
                .andExpect(jsonPath("$.snapshot.period.end").value("2026-03-31"));

        ready(upload(session, jpeg(0x778899), "2026-03-30", "37.5001", "127.0001"));
        mockMvc.perform(get("/api/v1/recaps/" + q1).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.snapshot.counts.photos").value(1));
    }

    @Test
    void lockedQuarterHidesSnapshotAndOtherCoupleGets404() throws Exception {
        MutableClockConfig.INSTANT.set(Instant.parse("2026-03-31T00:00:00Z"));
        Cookie session = couple("mina", "2026-01-01");
        MvcResult archive = mockMvc.perform(get("/api/v1/recaps").cookie(session)).andExpect(status().isOk()).andReturn();
        String q1 = findItem(archive, "QUARTERLY", 1);
        mockMvc.perform(get("/api/v1/recaps/" + q1).cookie(session))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.code").value("RECAP_LOCKED"))
                .andExpect(jsonPath("$.publishOn").value("2026-04-01"))
                .andExpect(jsonPath("$.snapshot").doesNotExist());

        UUID otherCouple = UUID.randomUUID();
        UUID otherRecap = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO couples (id, timezone, yearly_recap_month, yearly_recap_day, yearly_recap_next_year, created_at, updated_at) VALUES (?, 'Asia/Seoul', 12, 25, false, now(), now())",
                otherCouple);
        jdbc.update(
                """
                INSERT INTO recaps (id, couple_id, recap_type, year, quarter, period_start, period_end, cutoff_on, partial, publish_on, status, version, is_current, schema_version, triggered_by, created_at, updated_at)
                VALUES (?, ?, 'QUARTERLY', 2026, 1, '2026-01-01', '2026-03-31', '2026-03-31', false, '2026-04-01', 'READY', 1, true, 1, 'SCHEDULER', now(), now())
                """,
                otherRecap, otherCouple);
        mockMvc.perform(get("/api/v1/recaps/" + otherRecap).cookie(session)).andExpect(status().isNotFound());
    }

    @Test
    void samePlaceSameDayIsOneVisitAndMissingHomeOmitsFarthest() throws Exception {
        Cookie session = couple("mina", "2026-01-01");
        for (int i = 0; i < 5; i++) {
            ready(upload(session, jpeg(0x101010 * (i + 1)), "2026-02-02", "37.5000", "127.0000"));
        }
        String q1 = findItem(mockMvc.perform(get("/api/v1/recaps").cookie(session)).andReturn(), "QUARTERLY", 1);
        mockMvc.perform(get("/api/v1/recaps/" + q1).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.snapshot.counts.places").value(1))
                .andExpect(jsonPath("$.snapshot.topPlace.visitCount").value(1))
                .andExpect(jsonPath("$.snapshot.farthestPlace").value(nullValue()))
                .andExpect(jsonPath("$.snapshot.counts.memoryDays").value(0));
    }

    @Test
    void deletedPhotoIsHiddenAndCountsStay() throws Exception {
        Cookie session = couple("mina", "2026-01-01");
        String photoId = upload(session, jpeg(0xABCDEF), "2026-03-01", "37.5", "127.0");
        ready(photoId);
        String q1 = findItem(mockMvc.perform(get("/api/v1/recaps").cookie(session)).andReturn(), "QUARTERLY", 1);
        mockMvc.perform(delete("/api/v1/photos/" + photoId)
                        .cookie(session)
                        .with(SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/recaps/" + q1).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.snapshot.counts.photos").value(1))
                .andExpect(jsonPath("$.hiddenPhotoIds[0]").value(photoId));
    }

    @Test
    void yearlyDefaultPublishesOnChristmasAsPartialAndKeepsOldVersion() throws Exception {
        MutableClockConfig.INSTANT.set(Instant.parse("2026-12-25T00:00:00Z"));
        Cookie session = couple("mina", "2026-01-01");
        ready(upload(session, jpeg(0x13579B), "2026-12-25", "37.5", "127.0"));
        mockMvc.perform(get("/api/v1/recap-policy").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value(12))
                .andExpect(jsonPath("$.day").value(25))
                .andExpect(jsonPath("$.nextYear").value(false));
        String yearly = findYearly(mockMvc.perform(get("/api/v1/recaps").cookie(session)).andReturn());
        MvcResult first = mockMvc.perform(get("/api/v1/recaps/" + yearly).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.partial").value(true))
                .andExpect(jsonPath("$.cutoffOn").value("2026-12-25"))
                .andExpect(jsonPath("$.snapshot.slides[0].body").value("집계 기준 2026-12-25, 2026-12-26 이후는 포함되지 않음"))
                .andExpect(jsonPath("$.snapshot.previousYearCounts").value(nullValue()))
                .andExpect(jsonPath("$.snapshot.slides[1].body").value("359일"))
                .andReturn();
        mockMvc.perform(get("/api/v1/recaps/" + findItem(
                        mockMvc.perform(get("/api/v1/recaps").cookie(session)).andReturn(), "QUARTERLY", 4))
                        .cookie(session))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.publishOn").value("2027-01-01"));

        mockMvc.perform(post("/api/v1/recaps/" + yearly + "/regenerate")
                        .cookie(session)
                        .with(SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2));
        mockMvc.perform(get("/api/v1/recaps/" + yearly + "/versions").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        assertEquals(1, (Integer) JsonPath.read(first.getResponse().getContentAsString(), "$.version"));
        List<Integer> versions = jdbc.query("select version from recaps where recap_type = 'YEARLY' order by version",
                (rs, row) -> rs.getInt(1));
        assertEquals(List.of(1, 2), versions);
        assertTrue(jdbc.queryForObject("select count(*) from recaps where recap_type = 'YEARLY' and is_current", Integer.class) == 1);
        assertFalse(jdbc.queryForObject("select is_current from recaps where id = ?", Boolean.class, UUID.fromString(yearly)));
    }

    @Test
    void hundredthDayAndLeapAnniversaryFollowStartDate() throws Exception {
        MutableClockConfig.INSTANT.set(Instant.parse("2026-12-25T00:00:00Z"));
        Cookie session = couple("mina", "2026-01-01");
        String yearly = findYearly(mockMvc.perform(get("/api/v1/recaps").cookie(session)).andReturn());
        mockMvc.perform(get("/api/v1/recaps/" + yearly).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.snapshot.slides[2].body").value("359일"));

        MutableClockConfig.INSTANT.set(Instant.parse("2025-02-28T00:00:00Z"));
        jdbc.update("update couples set relationship_started_on = '2024-02-29', yearly_recap_month = 2, yearly_recap_day = 28, yearly_recap_next_year = false");
        jdbc.update("delete from recaps");
        String leapYearly = findYearly(mockMvc.perform(get("/api/v1/recaps").cookie(session)).andReturn());
        mockMvc.perform(get("/api/v1/recaps/" + leapYearly).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cutoffOn").value("2025-02-28"));
        mockMvc.perform(get("/api/v1/couples/current").cookie(session))
                .andExpect(jsonPath("$.daysTogether").value(366));
    }

    @Test
    void recapPlaysBundledAudioUntilACoupleUploadsOne() throws Exception {
        Cookie session = couple("mina", "2026-01-01");
        byte[] bundled = mockMvc.perform(get("/api/v1/recap-audio").cookie(session))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "audio/wav"))
                .andReturn()
                .getResponse()
                .getContentAsByteArray();
        assertEquals('R', bundled[0]);
        assertEquals('I', bundled[1]);
        assertEquals('F', bundled[2]);
        assertEquals('F', bundled[3]);

        byte[] mp3 = new byte[] {
                'I', 'D', '3', 3, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0
        };
        mockMvc.perform(multipart("/api/v1/recap-audio")
                        .file(new MockMultipartFile("file", "song.mp3", "audio/mpeg", mp3))
                        .param("licenseConfirmed", "true")
                        .cookie(session)
                        .with(SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/recap-audio").cookie(session))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "audio/mpeg"));

        mockMvc.perform(delete("/api/v1/recap-audio")
                        .cookie(session)
                        .with(SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/recap-audio").cookie(session))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "audio/wav"));
    }

    private String findItem(MvcResult archive, String type, int quarter) throws Exception {
        List<String> ids = JsonPath.read(
                archive.getResponse().getContentAsString(),
                "$.years[0].items[?(@.recapType=='" + type + "' && @.quarter==" + quarter + ")].id");
        return ids.get(0);
    }

    private String findYearly(MvcResult archive) throws Exception {
        List<String> ids = JsonPath.read(
                archive.getResponse().getContentAsString(),
                "$.years[0].items[?(@.recapType=='YEARLY')].id");
        return ids.get(0);
    }

    private Cookie couple(String loginId, String startedOn) throws Exception {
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
                        .content("""
                                {"displayName":"우리","relationshipStartedOn":"%s","nickname":"하늘"}
                                """.formatted(startedOn)))
                .andExpect(status().isOk());
        return session;
    }

    private void memory(Cookie session, String date) throws Exception {
        mockMvc.perform(post("/api/v1/memories")
                        .cookie(session)
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"데이트","memoryDate":"%s"}
                                """.formatted(date)))
                .andExpect(status().isCreated());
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
        geocoder.processNext();
        assertEquals("READY", jdbc.queryForObject("select status from photos where id = ?", String.class, UUID.fromString(photoId)));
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
    static class MutableClockConfig {
        static final AtomicReference<Instant> INSTANT = new AtomicReference<>(Instant.parse("2026-04-01T00:00:00Z"));

        @Bean
        @Primary
        Clock mutableClock() {
            return new Clock() {
                @Override
                public ZoneOffset getZone() {
                    return ZoneOffset.UTC;
                }

                @Override
                public Clock withZone(java.time.ZoneId zone) {
                    return Clock.fixed(INSTANT.get(), zone);
                }

                @Override
                public Instant instant() {
                    return INSTANT.get();
                }
            };
        }
    }
}
