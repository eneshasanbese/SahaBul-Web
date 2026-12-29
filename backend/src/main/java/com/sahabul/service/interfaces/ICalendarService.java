package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.calendar.CalendarDayResponse;
import com.sahabul.dto.calendar.CalendarResponse;
import com.sahabul.dto.calendar.ClosureRequest;
import com.sahabul.dto.calendar.PhoneBookingRequest;
import com.sahabul.dto.calendar.PhoneBookingResponse;
import java.time.LocalDate;

/** İşletmenin takvimi. Okuyan metotlar sahip askıdayken de çalışır (FR-70). */
public interface ICalendarService {

	/** Sahibin veya çalışanın kendi işletmesi. */
	CalendarResponse ownCalendar(CurrentUser currentUser);

	/** Yöneticinin açtığı işletme. */
	CalendarResponse calendarOf(Long businessId);

	/** Sahanın verilen günü; tarih null ise bugün. */
	CalendarDayResponse day(CurrentUser currentUser, Long pitchId, LocalDate date);

	/** Saatlerden biri bile çakışırsa hiçbiri kapanmaz (FR-20). */
	void close(CurrentUser currentUser, Long pitchId, ClosureRequest request);

	void reopen(CurrentUser currentUser, Long pitchId, Long closureId);

	PhoneBookingResponse addPhoneBooking(CurrentUser currentUser, Long pitchId, PhoneBookingRequest request);

}
