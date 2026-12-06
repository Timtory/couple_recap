package com.ourmoments.dev;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Docker가 없는 개발 PC에서 프로필 dev로 실행할 때만 PostgreSQL을 띄운다.
 */
public class DevPostgresEnvironmentPostProcessor implements EnvironmentPostProcessor {

    private static final int PORT = 54329;
    private static EmbeddedPostgres postgres;

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (!isDev(environment)) {
            return;
        }
        start();
        Map<String, Object> properties = new HashMap<>();
        properties.put("spring.datasource.url", "jdbc:postgresql://localhost:" + PORT + "/ourmoments");
        properties.put("spring.datasource.username", "postgres");
        properties.put("spring.datasource.password", "postgres");
        environment.getPropertySources().addFirst(new MapPropertySource("embeddedPostgres", properties));
    }

    private static boolean isDev(ConfigurableEnvironment environment) {
        for (String profile : environment.getActiveProfiles()) {
            if ("dev".equals(profile)) {
                return true;
            }
        }
        String configured = environment.getProperty("spring.profiles.active");
        if (configured == null) {
            return false;
        }
        for (String profile : configured.split(",")) {
            if ("dev".equals(profile.trim())) {
                return true;
            }
        }
        return false;
    }

    private static synchronized void start() {
        if (postgres != null) {
            return;
        }
        try {
            postgres = LocalPostgres.start(PORT, "C:/epg/ourmoments-dev", false);
            try (Connection connection = DriverManager.getConnection(
                    "jdbc:postgresql://localhost:" + PORT + "/postgres", "postgres", "postgres")) {
                connection.setAutoCommit(true);
                try (Statement statement = connection.createStatement()) {
                    ResultSet existing = statement.executeQuery(
                            "SELECT 1 FROM pg_database WHERE datname = 'ourmoments'");
                    if (!existing.next()) {
                        statement.execute("CREATE DATABASE ourmoments");
                    }
                }
            }
        } catch (Exception exception) {
            throw new IllegalStateException("개발용 PostgreSQL을 시작하지 못했습니다.", exception);
        }
    }
}
