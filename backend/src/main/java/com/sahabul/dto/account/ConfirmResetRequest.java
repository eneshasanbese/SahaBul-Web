package com.sahabul.dto.account;

import com.sahabul.auth.OneTimeCodes;
import com.sahabul.validation.ValidEmail;
import com.sahabul.validation.ValidPassword;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Parola sıfırlamanın 3. adımı: yeni parolayı yazma. */
public record ConfirmResetRequest(
		@ValidEmail String email,
		@NotNull(message = OneTimeCodes.PATTERN_MESSAGE)
		@Pattern(regexp = OneTimeCodes.PATTERN, message = OneTimeCodes.PATTERN_MESSAGE) String code,
		@ValidPassword String password) {
}
