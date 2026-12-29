package com.sahabul.dto.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangeNameRequest(
		@NotBlank(message = "Adını yaz.") @Size(max = 100, message = "Ad en çok 100 karakter olabilir.") String fullName) {
}
