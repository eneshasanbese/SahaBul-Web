package com.sahabul.dto.business;

import com.sahabul.util.Texts;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejectionRequest(
		@NotBlank(message = "Gerekçeyi yaz.")
		@Size(max = 500, message = "Gerekçe en çok 500 karakter olabilir.") String reason) {

	public RejectionRequest {
		reason = Texts.strip(reason);
	}

}
