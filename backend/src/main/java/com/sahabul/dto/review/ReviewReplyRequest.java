package com.sahabul.dto.review;

import com.sahabul.util.Texts;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Yoruma yazılan cevap (FR-47). */
public record ReviewReplyRequest(
		@NotBlank(message = "Cevabını yaz.")
		@Size(max = 500, message = "Cevap en çok 500 karakter olabilir.") String text) {

	public ReviewReplyRequest {
		text = Texts.strip(text);
	}

}
