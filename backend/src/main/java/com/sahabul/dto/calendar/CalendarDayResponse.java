package com.sahabul.dto.calendar;

import java.time.LocalDate;
import java.util.List;

/**
 * Bir sahanın bir günü. {@code slots} boşsa saha o gün kapalıdır; {@code hoursEntered} false ise çalışma saatleri
 * hiç girilmemiştir.
 */
public record CalendarDayResponse(LocalDate date, LocalDate today, boolean published, boolean hoursEntered,
		List<CalendarSlotResponse> slots) {
}
