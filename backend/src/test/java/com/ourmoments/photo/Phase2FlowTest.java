package com.ourmoments.photo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.ourmoments.common.error.ApiException;
import com.ourmoments.support.SharedPostgres;
import jakarta.servlet.http.Cookie;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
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
@Import(Phase2FlowTest.FixedClock.class)
class Phase2FlowTest {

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
    void datedAndUndatedPhotosAndDateCount() throws Exception {
        Cookie session = couple();
        String november = upload(session, jpeg(0x336699), "2026-11-02");
        ready(november);
        String december = upload(session, jpeg(0x993333), null);
        ready(december);

        mockMvc.perform(multipart("/api/v1/photos")
                        .file(new MockMultipartFile("file", "same.jpg", "image/jpeg", jpeg(0x336699)))
                        .cookie(session)
                        .with(SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_PHOTO"))
                .andExpect(jsonPath("$.photoId").value(november));

        mockMvc.perform(get("/api/v1/highlights/2026/11").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photoCount").value(1))
                .andExpect(jsonPath("$.dateCount").value(0))
                .andExpect(jsonPath("$.placeCount").value(0));
        mockMvc.perform(get("/api/v1/highlights/2026/12").cookie(session))
                .andExpect(jsonPath("$.photoCount").value(1))
                .andExpect(jsonPath("$.dateCount").value(0));

        mockMvc.perform(post("/api/v1/memories")
                        .cookie(session)
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"산책","memoryDate":"2026-11-02","photoIds":["%s"]}
                                """.formatted(november)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.coverPhotoId").value(november));

        String photoOnly = upload(session, jpeg(0x339933), "2026-11-03");
        ready(photoOnly);

        mockMvc.perform(get("/api/v1/highlights/2026/11").cookie(session))
                .andExpect(jsonPath("$.photoCount").value(2))
                .andExpect(jsonPath("$.dateCount").value(1));

        mockMvc.perform(get("/api/v1/home").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.couple.daysTogether").value(340))
                .andExpect(jsonPath("$.nextRecap").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.monthStats.photoCount").value(1));
    }

    @Test
    void otherCouplePhotoIsHiddenAndDeletionCanBeRestoredThenPurged() throws Exception {
        Cookie session = couple();
        String photoId = upload(session, jpeg(0x222222), "2026-12-01");
        ready(photoId);
        String userId = JsonPath.read(
                mockMvc.perform(get("/api/v1/auth/me").cookie(session)).andReturn().getResponse().getContentAsString(),
                "$.id");
        UUID otherCouple = UUID.randomUUID();
        UUID otherPhoto = UUID.randomUUID();
        jdbc.update(
                "insert into couples (id, display_name, timezone, created_at, updated_at) values (?, '다른', 'Asia/Seoul', now(), now())",
                otherCouple);
        jdbc.update(
                """
                insert into photos (
                    id, couple_id, uploaded_by, original_filename, content_hash, byte_size, mime_type,
                    original_path, counted_on, status, created_at, updated_at)
                values (?, ?, ?, 'other.jpg', ?, 8, 'image/jpeg', 'couples/other/originals/2026/12/other.jpg',
                    '2026-12-01', 'READY', now(), now())
                """,
                otherPhoto, otherCouple, UUID.fromString(userId), "a".repeat(64));
        mockMvc.perform(get("/api/v1/photos/" + otherPhoto).cookie(session)).andExpect(status().isNotFound());

        String original = jdbc.queryForObject("select original_path from photos where id = ?", String.class, UUID.fromString(photoId));
        assertTrue(Files.exists(DATA_ROOT.resolve(original)));
        mockMvc.perform(delete("/api/v1/photos/" + photoId)
                        .cookie(session)
                        .with(SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/photos/" + photoId).cookie(session)).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/photos/" + photoId + "/restore")
                        .cookie(session)
                        .with(SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/photos/" + photoId).cookie(session)).andExpect(status().isOk());

        jdbc.update("update photos set deleted_at = '2020-01-01T00:00:00Z' where id = ?", UUID.fromString(photoId));
        assertEquals(1, processor.purgeExpired(Instant.parse("2026-12-06T00:00:00Z")));
        assertFalse(Files.exists(DATA_ROOT.resolve(original)));
        mockMvc.perform(get("/api/v1/photos/" + photoId).cookie(session)).andExpect(status().isNotFound());
    }

    @Test
    void magicBytesAcceptHeicAndRejectSvg() {
        byte[] heic = new byte[12];
        heic[4] = 'f';
        heic[5] = 't';
        heic[6] = 'y';
        heic[7] = 'p';
        System.arraycopy("heic".getBytes(), 0, heic, 8, 4);
        assertEquals(ImageKinds.HEIC, ImageKinds.detect(heic));
        assertThrows(ApiException.class, () -> ImageKinds.detect("<svg xmlns='x'>".getBytes()));
    }

    @Test
    void orphanOriginalIsQuarantined() throws Exception {
        Path orphan = DATA_ROOT.resolve("couples/11111111-1111-1111-1111-111111111111/originals/2026/12/orphan.jpg");
        Files.createDirectories(orphan.getParent());
        Files.write(orphan, jpeg(0x111111));
        Files.setLastModifiedTime(orphan, java.nio.file.attribute.FileTime.from(Instant.parse("2020-01-01T00:00:00Z")));
        assertTrue(processor.quarantineOrphans(Instant.parse("2026-12-06T00:00:00Z")) >= 1);
        assertFalse(Files.exists(orphan));
        assertTrue(Files.exists(DATA_ROOT.resolve("couples/11111111-1111-1111-1111-111111111111/quarantine/orphan.jpg")));
    }

    private Cookie couple() throws Exception {
        MvcResult first = mockMvc.perform(post("/api/v1/auth/signup")
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loginId\":\"hana\",\"password\":\"password1\",\"displayName\":\"하나\"}"))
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

    private String upload(Cookie session, byte[] bytes, String takenOn) throws Exception {
        var request = multipart("/api/v1/photos")
                .file(new MockMultipartFile("file", "moment.jpg", "image/jpeg", bytes))
                .cookie(session)
                .with(SecurityMockMvcRequestPostProcessors.csrf());
        if (takenOn != null) {
            request.param("takenOn", takenOn);
        }
        MvcResult result = mockMvc.perform(request).andExpect(status().isCreated()).andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private void ready(String photoId) {
        assertTrue(processor.processNext());
        String status = jdbc.queryForObject("select status from photos where id = ?", String.class, UUID.fromString(photoId));
        assertEquals("READY", status);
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
