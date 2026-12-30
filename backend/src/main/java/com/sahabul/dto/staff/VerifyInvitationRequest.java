package com.sahabul.dto.staff;

import com.sahabul.auth.OneTimeCodes;
import com.sahabul.validation.ValidEmail;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Girişsiz kabulün 1. adımı: kodu kontrol etme. */
public record VerifyInvitationRequest(
		@ValidEmail String email,
		@NotNull(message = OneTimeCodes.PATTERN_MESSAGE)
		@Pattern(regexp = OneTimeCodes.PATTERN, message = OneTimeCodes.PATTERN_MESSAGE) String code) {
}
