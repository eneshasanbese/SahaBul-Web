package com.sahabul.dto.ad;

import jakarta.validation.constraints.NotNull;

/** Oyuncunun ilanda seçtiği satır (FR-51). */
public record JoinRequestCreateRequest(@NotNull(message = "Bir satır seç.") Long positionId) {
}
