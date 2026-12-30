package com.sahabul.dto.staff;

import com.sahabul.auth.OneTimeCodes;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Giriş yapmış oyuncunun kabulü; e-posta oturumdan bilinir. */
public record AcceptAsPlayerRequest(
		@NotNull(message = OneTimeCodes.PATTERN_MESSAGE)
		@Pattern(regexp = OneTimeCodes.PATTERN, message = OneTimeCodes.PATTERN_MESSAGE) String code) {
}
