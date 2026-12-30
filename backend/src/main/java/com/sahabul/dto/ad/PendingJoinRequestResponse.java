package com.sahabul.dto.ad;

/** İlan sahibinin gördüğü, cevap bekleyen istek. Telefon ancak kabulden sonra görünür (FR-53). */
public record PendingJoinRequestResponse(Long id, Long positionId, String playerName) {
}
