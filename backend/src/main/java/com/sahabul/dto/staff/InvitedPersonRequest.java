package com.sahabul.dto.staff;

import com.sahabul.util.Texts;
import com.sahabul.validation.ValidEmail;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Davet edilecek kişi. */
public record InvitedPersonRequest(
		@NotBlank(message = "Adını yaz.") @Size(max = 100, message = "Ad en çok 100 karakter olabilir.") String fullName,
		@ValidEmail String email) {

	public InvitedPersonRequest {
		fullName = Texts.strip(fullName);
	}

}
