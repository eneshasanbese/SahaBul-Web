package com.sahabul.controller.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.controller.interfaces.ICalendarController;
import com.sahabul.dto.calendar.CalendarDayResponse;
import com.sahabul.dto.calendar.CalendarResponse;
import com.sahabul.dto.calendar.ClosureRequest;
import com.sahabul.dto.calendar.PhoneBookingRequest;
import com.sahabul.dto.calendar.PhoneBookingResponse;
import com.sahabul.service.interfaces.ICalendarService;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class CalendarControllerImpl implements ICalendarController {

	private final ICalendarService calendarService;

	@Override
	public CalendarResponse ownCalendar(CurrentUser currentUser) {
		return calendarService.ownCalendar(currentUser);
	}

	@Override
	public CalendarResponse calendarOf(Long id) {
		return calendarService.calendarOf(id);
	}

	@Override
	public CalendarDayResponse day(CurrentUser currentUser, Long id, LocalDate date) {
		return calendarService.day(currentUser, id, date);
	}

	@Override
	public void close(CurrentUser currentUser, Long id, ClosureRequest request) {
		calendarService.close(currentUser, id, request);
	}

	@Override
	public void reopen(CurrentUser currentUser, Long id, Long closureId) {
		calendarService.reopen(currentUser, id, closureId);
	}

	@Override
	public PhoneBookingResponse addPhoneBooking(CurrentUser currentUser, Long id, PhoneBookingRequest request) {
		return calendarService.addPhoneBooking(currentUser, id, request);
	}

}
