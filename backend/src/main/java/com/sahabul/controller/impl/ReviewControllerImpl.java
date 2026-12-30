package com.sahabul.controller.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.controller.interfaces.IReviewController;
import com.sahabul.dto.booking.BookingDetailResponse;
import com.sahabul.dto.discovery.ReviewResponse;
import com.sahabul.dto.review.ReviewReplyRequest;
import com.sahabul.dto.review.ReviewRequest;
import com.sahabul.service.interfaces.IReviewWritingService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ReviewControllerImpl implements IReviewController {

	private final IReviewWritingService reviewWritingService;

	@Override
	public BookingDetailResponse review(CurrentUser currentUser, Long id, ReviewRequest request) {
		return reviewWritingService.review(currentUser, id, request);
	}

	@Override
	public ReviewResponse reply(CurrentUser currentUser, Long id, ReviewReplyRequest request) {
		return reviewWritingService.reply(currentUser, id, request);
	}

}
