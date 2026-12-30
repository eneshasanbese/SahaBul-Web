package com.sahabul.dto.staff;

import com.sahabul.auth.OneTimeCodes;
import com.sahabul.validation.OptionalPhone;
import com.sahabul.validation.ValidEmail;
import com.sahabul.validation.ValidPassword;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Girişsiz kabulün 2. adımı. Pasif hesapta {@code phone} gönderilmez; numara değişmez (FR-67). */
public record AcceptInvitationRequest(
		@ValidEmail String email,
		@NotNull(message = OneTimeCodes.PATTERN_MESSAGE)
		@Pattern(regexp = OneTimeCodes.PATTERN, message = OneTimeCodes.PATTERN_MESSAGE) String code,
		@OptionalPhone String phone,
		@ValidPassword String password) {
}
