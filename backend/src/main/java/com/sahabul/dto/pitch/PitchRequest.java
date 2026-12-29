package com.sahabul.dto.pitch;

import com.sahabul.util.Texts;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Yeni sahanın ve değiştirilen sahanın bilgileri. Kenardaki boşluklar doğrulamadan önce atılır. */
public record PitchRequest(
		@NotBlank(message = "Saha adını yaz.")
		@Size(max = 100, message = "Saha adı en çok 100 karakter olabilir.") String name,
		@Size(max = 1000, message = "Açıklama en çok 1000 karakter olabilir.") String description,
		@NotNull(message = "Saha türünü seç.") Boolean covered,
		@NotNull(message = "Kaça kaç oynandığını seç.")
		@Min(value = 5, message = "Kaça kaç oynandığını seç.")
		@Max(value = 11, message = "Kaça kaç oynandığını seç.") Integer playersPerSide,
		boolean hasShower,
		boolean hasParking) {

	public PitchRequest {
		name = Texts.strip(name);
		description = Texts.stripToNull(description);
	}

}
