package com.sahabul.dto.account;

import com.sahabul.enums.UserRole;

/** Yöneticide {@code phone} {@code null}'dur. {@code businessApproved} yalnız onaylı işletmesi olan sahipte doğrudur. */
public record AccountResponse(String fullName, String email, String phone, UserRole role, boolean businessApproved) {
}
