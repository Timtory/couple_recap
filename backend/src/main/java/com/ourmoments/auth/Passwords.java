package com.ourmoments.auth;

import com.ourmoments.common.error.ApiException;

public final class Passwords {

    private Passwords() {
    }

    public static void check(String password) {
        if (password == null || password.length() < 8 || password.length() > 72) {
            throw ApiException.validation("password", "비밀번호는 8자 이상 72자 이하여야 합니다.");
        }
    }
}
