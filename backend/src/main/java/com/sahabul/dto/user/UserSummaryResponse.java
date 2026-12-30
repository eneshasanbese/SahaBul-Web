package com.sahabul.dto.user;

import com.sahabul.enums.UserRole;
import com.sahabul.enums.UserStatus;
import java.time.Instant;

/**
 * Yöneticinin kullanıcı listesindeki satır. {@code status} askıda da değişmez; {@code suspendedAt} askıda değilse
 * null'dır. {@code businessApproved} yalnız onaylı işletmesi olan sahipte {@code true}'dur.
 */
public record UserSummaryResponse(Long id, String fullName, String email, UserRole role, UserStatus status,
		Instant suspendedAt, boolean businessApproved) {
}
