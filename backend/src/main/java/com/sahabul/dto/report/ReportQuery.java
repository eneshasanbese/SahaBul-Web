package com.sahabul.dto.report;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/** Raporun tarih aralığı ve sahası (FR-59). {@code to} aralığa dahildir; {@code pitchId} yoksa bütün sahalar. */
public record ReportQuery(
		@NotNull(message = "Başlangıç tarihini seç.") LocalDate from,
		@NotNull(message = "Bitiş tarihini seç.") LocalDate to,
		Long pitchId) {

	@AssertTrue(message = "Bitiş tarihi başlangıçtan önce olamaz.")
	public boolean isRange() {
		return from == null || to == null || !to.isBefore(from);
	}

}
