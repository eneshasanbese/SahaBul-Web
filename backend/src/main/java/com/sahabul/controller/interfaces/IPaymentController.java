package com.sahabul.controller.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.booking.HoldRequest;
import com.sahabul.dto.booking.HoldResponse;
import com.sahabul.dto.booking.PaymentRequest;
import com.sahabul.dto.booking.PaymentResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;

public interface IPaymentController {

	@PostMapping("/api/bookings")
	@ResponseStatus(HttpStatus.CREATED)
	HoldResponse hold(@AuthenticationPrincipal CurrentUser currentUser, @Valid @RequestBody HoldRequest request);

	@DeleteMapping("/api/bookings/{id}/hold")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void release(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id);

	@PostMapping("/api/bookings/{id}/payments")
	PaymentResponse pay(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id,
			@Valid @RequestBody PaymentRequest request);

	@GetMapping("/api/bookings/{id}/payments/{requestId}")
	PaymentResponse result(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id,
			@PathVariable UUID requestId);

}
