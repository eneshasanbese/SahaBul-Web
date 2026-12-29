package com.sahabul.dto.hours;

import java.util.List;

/** {@code current} bugün geçerli haftadır; bugün geçerli saat yoksa null. */
public record WorkingHoursResponse(List<WorkingDay> current, List<WorkingHoursChange> upcoming) {
}
