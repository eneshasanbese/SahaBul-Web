package com.sahabul.dto.ad;

import com.sahabul.util.Texts;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Kesinleşmiş rezervasyona açılan oyuncu ilanı (FR-48). */
public record AdRequest(
		@NotNull(message = "Bir rezervasyon seç.") Long bookingId,
		@Size(max = 500, message = "Not en çok 500 karakter olabilir.") String note,
		@NotEmpty(message = "En az bir oyuncu satırı ekle.")
		@Size(max = 5, message = "Bir ilanda en çok 5 satır olur.")
		List<@NotNull(message = "En az bir oyuncu satırı ekle.") @Valid AdPositionRequest> positions) {

	public AdRequest {
		note = Texts.stripToNull(note);
	}

}
