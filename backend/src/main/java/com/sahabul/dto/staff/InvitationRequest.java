package com.sahabul.dto.staff;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Çalışan daveti (FR-13). {@code wantedCount}: aranan çalışan sayısı, davet edilen kişi sayısı değildir. */
public record InvitationRequest(
		@NotNull(message = "Kaç çalışan aradığını yaz.")
		@Min(value = 1, message = "Kaç çalışan aradığını yaz.") Integer wantedCount,
		@NotEmpty(message = "En az bir kişi ekle.")
		@Size(max = 10, message = "En çok 10 kişi davet edilir.")
		List<@NotNull(message = "En az bir kişi ekle.") @Valid InvitedPersonRequest> people) {
}
