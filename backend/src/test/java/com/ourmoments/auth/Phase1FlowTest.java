package com.ourmoments.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ourmoments.support.SharedPostgres;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(Phase1FlowTest.FixedClock.class)
class Phase1FlowTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", SharedPostgres::jdbcUrl);
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
        registry.add("app.photo-worker-enabled", () -> "false");
        registry.add("app.data-root", () -> "C:/epg/ourmoments-files-test");
    }

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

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
    void twoPeopleConnectAndSeeDayCount() throws Exception {
        mockMvc.perform(get("/api/v1/auth/registration"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inviteRequired").value(false));

        MvcResult first = mockMvc.perform(post("/api/v1/auth/signup")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"loginId":"hana","password":"password1","displayName":"하나"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.coupleId").value(org.hamcrest.Matchers.nullValue()))
                .andReturn();

        var session = first.getResponse().getCookie("OURMOMENTS_SESSION");
        mockMvc.perform(post("/api/v1/couples")
                        .cookie(session)
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"displayName":"우리","relationshipStartedOn":"2026-01-01","nickname":"하늘"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.daysTogether").value(340))
                .andExpect(jsonPath("$.members[0].nickname").value("하늘"));

        MvcResult invitation = mockMvc.perform(post("/api/v1/couples/current/invitations")
                        .cookie(session)
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isOk())
                .andReturn();
        String code = com.jayway.jsonpath.JsonPath.read(invitation.getResponse().getContentAsString(), "$.code");

        mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(session)
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/signup")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"loginId":"second","password":"password1","displayName":"둘"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        MvcResult second = mockMvc.perform(post("/api/v1/auth/signup")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"loginId":"second","password":"password1","displayName":"둘","nickname":"바다","invitationCode":"%s"}
                                """.formatted(code)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nickname").value("바다"))
                .andReturn();

        mockMvc.perform(get("/api/v1/couples/current").cookie(second.getResponse().getCookie("OURMOMENTS_SESSION")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.daysTogether").value(340))
                .andExpect(jsonPath("$.members.length()").value(2));

        mockMvc.perform(post("/api/v1/couples")
                        .cookie(second.getResponse().getCookie("OURMOMENTS_SESSION"))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nickname":"다른"}
                                """))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/v1/auth/signup")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"loginId":"third","password":"password1","displayName":"셋","invitationCode":"%s"}
                                """.formatted(code)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVITATION_INVALID"));
    }

    @Test
    void expiredInvitationAndOtherCoupleAreRejected() throws Exception {
        MvcResult first = mockMvc.perform(post("/api/v1/auth/signup")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"loginId":"owner","password":"password1","displayName":"주인"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        var session = first.getResponse().getCookie("OURMOMENTS_SESSION");
        mockMvc.perform(post("/api/v1/couples")
                        .cookie(session)
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"relationshipStartedOn":"2024-02-29","nickname":"주인"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/anniversaries/upcoming?limit=8").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.title == '3주년')].occursOn").value(org.hamcrest.Matchers.hasItem("2027-02-28")));

        MvcResult invitation = mockMvc.perform(post("/api/v1/couples/current/invitations")
                        .cookie(session)
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andReturn();
        String invitationId = com.jayway.jsonpath.JsonPath.read(invitation.getResponse().getContentAsString(), "$.id");
        jdbc.update(
                "UPDATE couple_invitations SET expires_at = ? WHERE id = ?",
                java.sql.Timestamp.from(Instant.parse("2020-01-01T00:00:00Z")),
                UUID.fromString(invitationId));
        String code = com.jayway.jsonpath.JsonPath.read(invitation.getResponse().getContentAsString(), "$.code");
        mockMvc.perform(post("/api/v1/auth/signup")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"loginId":"late","password":"password1","displayName":"늦음","invitationCode":"%s"}
                                """.formatted(code)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVITATION_INVALID"));

        UUID otherCouple = UUID.randomUUID();
        UUID otherAnniversary = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO couples (id, timezone, created_at, updated_at) VALUES (?, 'Asia/Seoul', now(), now())",
                otherCouple);
        jdbc.update(
                """
                INSERT INTO anniversaries
                    (id, couple_id, kind, title, recurrence, occurs_on, notify_enabled, created_at, updated_at)
                VALUES (?, ?, 'CUSTOM', '비밀', 'ONCE', '2026-12-25', true, now(), now())
                """,
                otherAnniversary, otherCouple);
        mockMvc.perform(delete("/api/v1/anniversaries/" + otherAnniversary)
                        .cookie(session)
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/auth/me").cookie(session))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/couples/current"))
                .andExpect(status().isUnauthorized());
    }

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.parse("2026-12-06T00:00:00Z"), ZoneOffset.UTC);
        }
    }

    @Test
    void nicknameChangeDoesNotTouchThePartner() throws Exception {
        MvcResult first = mockMvc.perform(post("/api/v1/auth/signup")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"loginId":"solo","password":"password1","displayName":"솔로"}
                                """))
                .andReturn();
        var session = first.getResponse().getCookie("OURMOMENTS_SESSION");
        mockMvc.perform(post("/api/v1/couples")
                        .cookie(session)
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"처음\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/users/me")
                        .cookie(session)
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"나중\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("나중"));
    }
}
