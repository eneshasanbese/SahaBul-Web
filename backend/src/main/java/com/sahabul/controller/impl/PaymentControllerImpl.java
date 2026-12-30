package com.sahabul.controller.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.controller.interfaces.IPaymentController;
import com.sahabul.dto.booking.HoldRequest;
import com.sahabul.dto.booking.HoldResponse;
import com.sahabul.dto.booking.PaymentRequest;
import com.sahabul.dto.booking.PaymentResponse;
import com.sahabul.service.interfaces.IHoldService;
import com.sahabul.service.interfaces.IPaymentService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PaymentControllerImpl implements IPaymentController {

	private final IHoldService holdService;

	private final IPaymentService paymentService;

	@Override
	public HoldResponse hold(CurrentUser currentUser, HoldRequest request) {
		return holdService.hold(currentUser, request);
	}

	@Override
	public void release(CurrentUser currentUser, Long id) {
		holdService.release(currentUser, id);
	}

	@Override
	public PaymentResponse pay(CurrentUser currentUser, Long id, PaymentRequest request) {
		return paymentService.pay(currentUser, id, request);
	}

	@Override
	public PaymentResponse result(CurrentUser currentUser, Long id, UUID requestId) {
		return paymentService.result(currentUser, id, requestId);
	}

}
