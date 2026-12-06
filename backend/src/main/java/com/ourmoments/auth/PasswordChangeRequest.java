package com.ourmoments.auth;

public record PasswordChangeRequest(String currentPassword, String newPassword) {
}
