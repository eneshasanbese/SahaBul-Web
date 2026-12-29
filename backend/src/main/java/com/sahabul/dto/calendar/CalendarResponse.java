package com.sahabul.dto.calendar;

import java.util.List;

/** Takvimin başlığı ve ekleniş sırasıyla sahaları. */
public record CalendarResponse(String businessName, boolean ownerSuspended, List<CalendarPitchResponse> pitches) {
}
