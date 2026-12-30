package com.sahabul.dto.booking;

import com.sahabul.util.Texts;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** İşletmenin veya yöneticinin iptal gerekçesi (FR-42, FR-69). */
public record CancellationRequest(
		@NotBlank(message = "Gerekçeyi yaz.")
		@Size(max = 500, message = "Gerekçe en çok 500 karakter olabilir.") String reason) {

	public CancellationRequest {
		reason = Texts.strip(reason);
	}

}
