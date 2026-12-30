package com.sahabul.dto.booking;

import jakarta.validation.constraints.NotNull;
import java.time.Instant;

public record HoldRequest(
		@NotNull(message = "Bir saha seç.") Long pitchId,
		@NotNull(message = "Bir saat seç.") Instant startsAt) {
}
