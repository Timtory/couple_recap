package com.ourmoments.auth;

import java.util.UUID;

public record MeResponse(
        UUID id,
        String loginId,
        String displayName,
        String nickname,
        UUID coupleId,
        String csrfToken) {
}
