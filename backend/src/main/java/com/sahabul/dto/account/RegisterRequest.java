package com.sahabul.dto.account;

import com.sahabul.enums.UserRole;
import com.sahabul.validation.SelfRegistrationRole;
import com.sahabul.validation.ValidEmail;
import com.sahabul.validation.ValidPassword;
import com.sahabul.validation.ValidPhone;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
		@SelfRegistrationRole UserRole role,
		@NotBlank(message = "Adını yaz.") @Size(max = 100, message = "Ad en çok 100 karakter olabilir.") String fullName,
		@ValidEmail String email,
		@ValidPhone String phone,
		@ValidPassword String password) {
}
