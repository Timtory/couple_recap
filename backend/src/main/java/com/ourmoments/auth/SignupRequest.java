package com.ourmoments.auth;

public record SignupRequest(String invitationCode, String loginId, String password, String displayName, String nickname) {
}
