package com.sahabul.dto.report;

import com.sahabul.dto.calendar.CalendarPitchResponse;
import java.math.BigDecimal;
import java.util.List;

/**
 * Seçilen aralığın doluluğu ve geliri (FR-59, FR-60). Yalnız başlamış saatler sayılır.
 *
 * @param pitches işletmenin bütün sahaları, tek saha seçilse de
 * @param closedHours kapatıldığı için {@code openHours}'a girmeyen saatler
 * @param occupancyPercent açık saat yoksa {@code null}
 * @param appIncome alınan ödemeler, iadeler düşülmüş
 * @param occupancy saat sırasıyla, en az bir hücresi dolu satırlar
 */
public record ReportResponse(List<CalendarPitchResponse> pitches, int openHours, int bookedHours, int closedHours,
		Integer occupancyPercent, int appBookings, BigDecimal appIncome, int phoneBookings, BigDecimal phoneIncome,
		BigDecimal totalIncome, List<OccupancyRow> occupancy) {
}
