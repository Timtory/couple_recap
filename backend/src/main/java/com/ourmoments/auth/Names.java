package com.ourmoments.auth;

import com.ourmoments.common.error.ApiException;

public final class Names {

    private Names() {
    }

    public static String displayName(String raw) {
        return required(raw, "displayName", "이름을 입력해 주세요.", 40);
    }

    public static String nickname(String raw) {
        return required(raw, "nickname", "닉네임을 입력해 주세요.", 30);
    }

    public static String optionalCoupleName(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        if (value.length() > 40) {
            throw ApiException.validation("displayName", "커플 이름은 40자 이하여야 합니다.");
        }
        return value;
    }

    private static String required(String raw, String field, String message, int max) {
        if (raw == null || raw.isBlank()) {
            throw ApiException.validation(field, message);
        }
        String value = raw.trim();
        if (value.length() > max) {
            throw ApiException.validation(field, max + "자 이하여야 합니다.");
        }
        return value;
    }
}
