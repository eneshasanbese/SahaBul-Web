package com.sahabul.dto.account;

import com.sahabul.auth.OneTimeCodes;
import com.sahabul.validation.ValidEmail;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Parola sıfırlamanın 2. adımı: kodu kontrol etme. */
public record VerifyResetRequest(
		@ValidEmail String email,
		@NotNull(message = OneTimeCodes.PATTERN_MESSAGE)
		@Pattern(regexp = OneTimeCodes.PATTERN, message = OneTimeCodes.PATTERN_MESSAGE) String code) {
}
