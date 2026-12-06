package com.ourmoments.support;

import com.ourmoments.dev.LocalPostgres;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

public final class SharedPostgres {

    private static final int PORT = 55432;
    private static EmbeddedPostgres postgres;

    private SharedPostgres() {
    }

    public static synchronized String jdbcUrl() {
        if (postgres == null) {
            try {
                postgres = LocalPostgres.start(PORT, "C:/epg/ourmoments-test", true);
                try (Connection connection = DriverManager.getConnection(
                        "jdbc:postgresql://localhost:" + PORT + "/postgres", "postgres", "postgres")) {
                    connection.setAutoCommit(true);
                    try (Statement statement = connection.createStatement()) {
                        ResultSet existing = statement.executeQuery(
                                "SELECT 1 FROM pg_database WHERE datname = 'ourmoments_test'");
                        if (!existing.next()) {
                            statement.execute("CREATE DATABASE ourmoments_test");
                        }
                    }
                }
            } catch (Exception exception) {
                throw new IllegalStateException(exception);
            }
        }
        return "jdbc:postgresql://localhost:" + PORT + "/ourmoments_test";
    }
}
