package com.ourmoments.auth;

import com.ourmoments.common.error.ApiException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class LoginAttemptGuard {

    private static final int LIMIT = 8;
    private static final long LOCK_SECONDS = 60;

    private final Map<String, Attempt> attempts = new ConcurrentHashMap<>();

    public void check(String loginId) {
        Attempt attempt = attempts.get(loginId);
        if (attempt != null && attempt.lockedUntil.isAfter(Instant.now())) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS", "잠시 후 다시 로그인해 주세요.");
        }
    }

    public void failure(String loginId) {
        attempts.compute(loginId, (key, current) -> {
            int count = current == null || current.lockedUntil.isBefore(Instant.now()) ? 1 : current.count + 1;
            Instant lockedUntil = count >= LIMIT ? Instant.now().plusSeconds(LOCK_SECONDS) : Instant.EPOCH;
            return new Attempt(count >= LIMIT ? 0 : count, lockedUntil);
        });
    }

    public void success(String loginId) {
        attempts.remove(loginId);
    }

    private record Attempt(int count, Instant lockedUntil) {
    }
}
