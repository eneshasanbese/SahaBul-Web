package com.sahabul.controller.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.account.SessionResponse;
import com.sahabul.dto.staff.AcceptAsPlayerRequest;
import com.sahabul.dto.staff.AcceptInvitationRequest;
import com.sahabul.dto.staff.InvitationStepResponse;
import com.sahabul.dto.staff.VerifyInvitationRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;

public interface IInvitationController {

	@PostMapping("/api/invitations/verify")
	InvitationStepResponse verify(@Valid @RequestBody VerifyInvitationRequest request);

	@PostMapping("/api/invitations/accept")
	SessionResponse accept(@Valid @RequestBody AcceptInvitationRequest request);

	@PostMapping("/api/invitations/accept-as-player")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void acceptAsPlayer(@AuthenticationPrincipal CurrentUser currentUser,
			@Valid @RequestBody AcceptAsPlayerRequest request);

}
