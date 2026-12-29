package com.sahabul.dto.account;

import com.sahabul.validation.ValidEmail;
import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
		@ValidEmail String email,
		@NotBlank(message = "Parolanı yaz.") String password) {
}
