package com.sahabul.dto.staff;

import java.time.Instant;
import java.util.List;

public record InvitationResponse(Long id, int wantedCount, int acceptedCount, InvitationStatus status,
		Instant expiresAt, List<RecipientResponse> recipients) {
}
