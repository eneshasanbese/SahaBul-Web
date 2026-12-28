package com.sahabul.auth;

import com.sahabul.enums.UserRole;

/** Giriş yapan kullanıcı; controller arayüzünde {@code @AuthenticationPrincipal} ile alınır. */
public record CurrentUser(Long sessionId, Long userId, UserRole role) {
}
