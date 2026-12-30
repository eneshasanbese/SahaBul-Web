package com.sahabul.controller.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.booking.BookingCardResponse;
import com.sahabul.dto.booking.BookingDetailResponse;
import com.sahabul.dto.booking.BookingTab;
import com.sahabul.dto.booking.CancellationRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

public interface IBookingController {

	@GetMapping("/api/bookings")
	PageResponse<BookingCardResponse> list(@AuthenticationPrincipal CurrentUser currentUser,
			@RequestParam(defaultValue = "UPCOMING") BookingTab tab, @Valid PageQuery page);

	@GetMapping("/api/bookings/{id}")
	BookingDetailResponse detail(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id);

	@PostMapping("/api/bookings/{id}/cancel")
	BookingDetailResponse cancelOwn(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id);

	@PostMapping("/api/bookings/{id}/staff-cancel")
	BookingDetailResponse cancelByStaff(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id,
			@Valid @RequestBody CancellationRequest request);

}
