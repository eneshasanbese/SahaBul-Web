package com.sahabul.dto.complaint;

import com.sahabul.enums.ComplaintReason;
import com.sahabul.util.Texts;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Yorum, cevap veya ilan şikâyeti (FR-62). */
public record ComplaintRequest(
		@NotNull(message = "Bir neden seç.") ComplaintReason reason,
		@Size(max = 300, message = "Açıklama en çok 300 karakter olabilir.") String description) {

	public ComplaintRequest {
		description = Texts.stripToNull(description);
	}

}
