package com.sahabul.dto.hours;

import com.sahabul.validation.ValidWeek;
import java.time.LocalDate;
import java.util.List;

/** {@code validFrom} null ise değişiklik bugün başlar. */
public record WorkingHoursRequest(LocalDate validFrom, @ValidWeek List<WorkingDay> days) {
}
