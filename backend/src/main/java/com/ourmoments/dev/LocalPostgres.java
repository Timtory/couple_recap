package com.ourmoments.dev;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 사용자 폴더 경로에 UTF-8이 아닌 문자가 있으면 Postgres initdb가 실패한다.
 * 바이너리와 데이터 디렉터리를 ASCII 경로에 둔다.
 */
public final class LocalPostgres {

    private LocalPostgres() {
    }

    public static EmbeddedPostgres start(int port, String dataDirectory, boolean clean) {
        try {
            Files.createDirectories(Path.of("C:/epg/tmp"));
            Files.createDirectories(Path.of("C:/epg/work"));
            System.setProperty("java.io.tmpdir", "C:\\epg\\tmp");
            return EmbeddedPostgres.builder()
                    .setPort(port)
                    .setDataDirectory(dataDirectory)
                    .setCleanDataDirectory(clean)
                    .setOverrideWorkingDirectory(new File("C:/epg/work"))
                    .setLocaleConfig("locale", "C")
                    .start();
        } catch (IOException exception) {
            throw new IllegalStateException("로컬 PostgreSQL을 시작하지 못했습니다.", exception);
        }
    }
}
