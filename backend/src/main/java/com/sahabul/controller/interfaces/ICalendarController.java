package com.sahabul.controller.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.calendar.CalendarDayResponse;
import com.sahabul.dto.calendar.CalendarResponse;
import com.sahabul.dto.calendar.ClosureRequest;
import com.sahabul.dto.calendar.PhoneBookingRequest;
import com.sahabul.dto.calendar.PhoneBookingResponse;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

public interface ICalendarController {

	@GetMapping("/api/business/calendar")
	CalendarResponse ownCalendar(@AuthenticationPrincipal CurrentUser currentUser);

	@GetMapping("/api/admin/businesses/{id}/calendar")
	CalendarResponse calendarOf(@PathVariable Long id);

	@GetMapping("/api/pitches/{id}/calendar")
	CalendarDayResponse day(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id,
			@RequestParam(required = false) LocalDate date);

	@PostMapping("/api/business/pitches/{id}/closures")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void close(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id,
			@Valid @RequestBody ClosureRequest request);

	@DeleteMapping("/api/business/pitches/{id}/closures/{closureId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void reopen(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id,
			@PathVariable Long closureId);

	@PostMapping("/api/business/pitches/{id}/phone-bookings")
	@ResponseStatus(HttpStatus.CREATED)
	PhoneBookingResponse addPhoneBooking(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id,
			@Valid @RequestBody PhoneBookingRequest request);

}
