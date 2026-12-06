package com.ourmoments.auth;

import com.ourmoments.common.error.ApiException;
import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

public final class LoginIds {

    private static final Pattern PATTERN = Pattern.compile("^[\\p{L}\\p{N}_]{3,30}$");

    private LoginIds() {
    }

    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            throw ApiException.validation("loginId", "아이디를 입력해 주세요.");
        }
        String value = Normalizer.normalize(raw.trim(), Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        if (!PATTERN.matcher(value).matches()) {
            throw ApiException.validation("loginId", "아이디는 3~30자의 글자, 숫자, 밑줄만 사용할 수 있습니다.");
        }
        return value;
    }
}
