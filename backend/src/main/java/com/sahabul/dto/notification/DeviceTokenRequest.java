package com.sahabul.dto.notification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Telefonun FCM anahtarı. */
public record DeviceTokenRequest(
		@NotBlank(message = "Cihaz anahtarı boş olamaz.")
		@Size(max = 512, message = "Cihaz anahtarı en çok 512 karakter olabilir.") String token) {
}
