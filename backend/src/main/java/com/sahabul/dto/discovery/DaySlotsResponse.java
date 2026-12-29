package com.sahabul.dto.discovery;

import java.time.LocalDate;
import java.util.List;

/**
 * Bir günün başlamamış saatleri. {@code closed}, sahanın o gün hiç açılmadığını bildirir; {@code closed} false ve
 * liste boşsa bugünün saatleri bitmiştir.
 */
public record DaySlotsResponse(LocalDate date, LocalDate today, boolean closed, List<SlotResponse> slots) {
}
