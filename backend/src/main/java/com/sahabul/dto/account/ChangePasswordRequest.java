package com.sahabul.dto.account;

import com.sahabul.validation.ValidPassword;
import jakarta.validation.constraints.NotBlank;

public record ChangePasswordRequest(
		@NotBlank(message = "Mevcut parolanı yaz.") String currentPassword,
		@ValidPassword String newPassword) {
}
