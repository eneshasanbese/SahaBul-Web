package com.sahabul.dto.calendar;

import com.sahabul.entity.Booking;
import com.sahabul.entity.SlotClosure;
import com.sahabul.enums.BookingSource;
import com.sahabul.enums.BookingStatus;
import java.math.BigDecimal;
import java.time.Instant;

/** Takvimdeki bir saat. Türünün kullanmadığı alanlar null'dır. */
public record CalendarSlotResponse(Instant startsAt, boolean started, SlotType type, Long bookingId,
		String customerName, BigDecimal price, Instant holdExpiresAt, Long closureId, String closedByName) {

	/** {@code price}, sahanın fiyatı eksikse null'dır. */
	public static CalendarSlotResponse free(Instant startsAt, boolean started, BigDecimal price) {
		return new CalendarSlotResponse(startsAt, started, SlotType.FREE, null, null, price, null, null, null);
	}

	public static CalendarSlotResponse closed(SlotClosure closure, boolean started) {
		return new CalendarSlotResponse(closure.getStartsAt(), started, SlotType.CLOSED, null, null, null, null,
				closure.getId(), closure.getClosedByName());
	}

	/** Rezervasyon veya ödemesi beklenen saat. Ödeme beklenirken oyuncunun adı ve tutar gösterilmez. */
	public static CalendarSlotResponse booked(Booking booking, boolean started) {
		if (booking.getStatus() == BookingStatus.HELD) {
			return new CalendarSlotResponse(booking.getStartsAt(), started, SlotType.HELD, null, null, null,
					booking.getHoldExpiresAt(), null, null);
		}
		boolean byPhone = booking.getSource() == BookingSource.PHONE;
		String customerName = byPhone ? booking.getCustomerName() : booking.getPlayer().getFullName();
		return new CalendarSlotResponse(booking.getStartsAt(), started, byPhone ? SlotType.PHONE : SlotType.APP,
				booking.getId(), customerName, booking.getPrice(), null, null, null);
	}

}
