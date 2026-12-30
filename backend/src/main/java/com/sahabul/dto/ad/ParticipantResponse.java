package com.sahabul.dto.ad;

/** İlan sahibinin gördüğü, kabul edilmiş oyuncu; {@code id} isteğin kimliğidir. */
public record ParticipantResponse(Long id, Long positionId, String playerName, String phone) {
}
