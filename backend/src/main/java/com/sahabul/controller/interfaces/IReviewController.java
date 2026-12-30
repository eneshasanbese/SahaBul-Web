package com.sahabul.controller.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.booking.BookingDetailResponse;
import com.sahabul.dto.discovery.ReviewResponse;
import com.sahabul.dto.review.ReviewReplyRequest;
import com.sahabul.dto.review.ReviewRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;

public interface IReviewController {

	@PostMapping("/api/bookings/{id}/review")
	@ResponseStatus(HttpStatus.CREATED)
	BookingDetailResponse review(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id,
			@Valid @RequestBody ReviewRequest request);

	@PostMapping("/api/reviews/{id}/replies")
	@ResponseStatus(HttpStatus.CREATED)
	ReviewResponse reply(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id,
			@Valid @RequestBody ReviewReplyRequest request);

}
