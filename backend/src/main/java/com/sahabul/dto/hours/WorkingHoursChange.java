package com.sahabul.dto.hours;

import java.time.LocalDate;
import java.util.List;

/** İleri tarihli saat değişikliği. */
public record WorkingHoursChange(LocalDate validFrom, List<WorkingDay> days) {
}
