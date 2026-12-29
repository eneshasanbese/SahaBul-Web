package com.sahabul.dto.calendar;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

/** Kapatılacak ilk saat ve ondan başlayarak art arda kaç saat kapanacağı. */
public record ClosureRequest(
		@NotNull(message = "Başlangıç saatini seç.") Instant startsAt,
		@NotNull(message = "Bitiş saatini seç.")
		@Min(value = 1, message = "Bitiş saatini seç.")
		@Max(value = 24, message = "Bitiş saatini seç.") Integer hourCount) {
}
