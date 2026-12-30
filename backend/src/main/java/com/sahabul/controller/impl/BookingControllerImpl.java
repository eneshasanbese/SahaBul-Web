package com.sahabul.controller.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.controller.interfaces.IBookingController;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.booking.BookingCardResponse;
import com.sahabul.dto.booking.BookingDetailResponse;
import com.sahabul.dto.booking.BookingTab;
import com.sahabul.dto.booking.CancellationRequest;
import com.sahabul.service.interfaces.IBookingService;
import com.sahabul.service.interfaces.ICancellationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class BookingControllerImpl implements IBookingController {

	private final IBookingService bookingService;

	private final ICancellationService cancellationService;

	@Override
	public PageResponse<BookingCardResponse> list(CurrentUser currentUser, BookingTab tab, PageQuery page) {
		return bookingService.list(currentUser, tab, page);
	}

	@Override
	public BookingDetailResponse detail(CurrentUser currentUser, Long id) {
		return bookingService.detail(currentUser, id);
	}

	@Override
	public BookingDetailResponse cancelOwn(CurrentUser currentUser, Long id) {
		return cancellationService.cancelOwn(currentUser, id);
	}

	@Override
	public BookingDetailResponse cancelByStaff(CurrentUser currentUser, Long id, CancellationRequest request) {
		return cancellationService.cancelByStaff(currentUser, id, request);
	}

}
