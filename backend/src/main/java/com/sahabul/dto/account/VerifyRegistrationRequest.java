package com.sahabul.dto.account;

import com.sahabul.auth.OneTimeCodes;
import com.sahabul.validation.ValidEmail;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** {@code password}: kayıtta yazılan parola. */
public record VerifyRegistrationRequest(
		@ValidEmail String email,
		@NotNull(message = OneTimeCodes.PATTERN_MESSAGE)
		@Pattern(regexp = OneTimeCodes.PATTERN, message = OneTimeCodes.PATTERN_MESSAGE) String code,
		@NotBlank(message = "Parolanı yaz.") String password) {
}
