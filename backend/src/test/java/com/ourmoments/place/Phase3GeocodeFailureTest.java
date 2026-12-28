package com.ourmoments.place;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.ourmoments.photo.PhotoProcessor;
import com.ourmoments.support.SharedPostgres;
import jakarta.servlet.http.Cookie;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.file.Path;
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
@Import(Phase3GeocodeFailureTest.BrokenGeocoder.class)
class Phase3GeocodeFailureTest {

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
    void providerOutageLeavesPhotoReadyAndLimitsCalls() throws Exception {
        MvcResult signup = mockMvc.perform(post("/api/v1/auth/signup")
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"loginId\":\"geo1\",\"password\":\"password1\",\"displayName\":\"하나\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie session = signup.getResponse().getCookie("OURMOMENTS_SESSION");
        mockMvc.perform(post("/api/v1/couples")
                        .cookie(session)
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"하늘\"}"))
                .andExpect(status().isOk());

        String first = upload(session, 0x111111);
        String second = upload(session, 0x222222);
        assertTrue(processor.processNext());
        assertTrue(processor.processNext());
        assertEquals("READY", photoStatus(first));
        assertTrue(geocoder.processNext());
        assertFalse(geocoder.processNext());
        assertEquals("READY", photoStatus(first));
        assertEquals("READY", photoStatus(second));
        Integer failedPhotos = jdbc.queryForObject("select count(*) from photos where status = 'FAILED'", Integer.class);
        Integer attempted = jdbc.queryForObject(
                "select count(*) from photo_processing_jobs where job_type = 'GEOCODE' and attempts = 1", Integer.class);
        assertEquals(0, failedPhotos);
        assertEquals(1, attempted);
    }

    private String upload(Cookie session, int rgb) throws Exception {
        MvcResult result = mockMvc.perform(multipart("/api/v1/photos")
                        .file(new MockMultipartFile("file", "moment.jpg", "image/jpeg", jpeg(rgb)))
                        .param("takenOn", "2026-05-01")
                        .param("latitude", "37.5")
                        .param("longitude", "127.0")
                        .cookie(session)
                        .with(SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private String photoStatus(String photoId) {
        return jdbc.queryForObject("select status from photos where id = ?::uuid", String.class, photoId);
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
    static class BrokenGeocoder {
        @Bean
        @Primary
        GeocodeClient broken() {
            return new GeocodeClient() {
                @Override
                public boolean configured() {
                    return true;
                }

                @Override
                public GeocodeResult reverse(BigDecimal latitude, BigDecimal longitude) {
                    throw new IllegalStateException("down");
                }
            };
        }
    }
}
