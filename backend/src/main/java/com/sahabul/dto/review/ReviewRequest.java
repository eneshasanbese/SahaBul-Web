package com.sahabul.dto.review;

import com.sahabul.util.Texts;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Oyuncunun puanı ve yorumu (FR-45). */
public record ReviewRequest(
		@NotNull(message = "Puan seç.")
		@Min(value = 1, message = "Puan 1 ile 5 arasında olmalı.")
		@Max(value = 5, message = "Puan 1 ile 5 arasında olmalı.") Integer rating,
		@NotBlank(message = "Yorumunu yaz.")
		@Size(max = 500, message = "Yorum en çok 500 karakter olabilir.") String comment) {

	public ReviewRequest {
		comment = Texts.strip(comment);
	}

}
