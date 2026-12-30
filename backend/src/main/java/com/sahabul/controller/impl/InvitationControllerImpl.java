package com.sahabul.controller.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.controller.interfaces.IInvitationController;
import com.sahabul.dto.account.SessionResponse;
import com.sahabul.dto.staff.AcceptAsPlayerRequest;
import com.sahabul.dto.staff.AcceptInvitationRequest;
import com.sahabul.dto.staff.InvitationStepResponse;
import com.sahabul.dto.staff.VerifyInvitationRequest;
import com.sahabul.service.interfaces.IInvitationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class InvitationControllerImpl implements IInvitationController {

	private final IInvitationService invitationService;

	@Override
	public InvitationStepResponse verify(VerifyInvitationRequest request) {
		return invitationService.verify(request);
	}

	@Override
	public SessionResponse accept(AcceptInvitationRequest request) {
		return invitationService.accept(request);
	}

	@Override
	public void acceptAsPlayer(CurrentUser currentUser, AcceptAsPlayerRequest request) {
		invitationService.acceptAsPlayer(currentUser, request);
	}

}
