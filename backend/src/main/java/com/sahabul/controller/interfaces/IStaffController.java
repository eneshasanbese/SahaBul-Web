package com.sahabul.controller.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.staff.InvitationRequest;
import com.sahabul.dto.staff.StaffResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;

public interface IStaffController {

	@GetMapping("/api/business/staff")
	StaffResponse get(@AuthenticationPrincipal CurrentUser currentUser);

	@PostMapping("/api/business/invitations")
	@ResponseStatus(HttpStatus.CREATED)
	StaffResponse invite(@AuthenticationPrincipal CurrentUser currentUser,
			@Valid @RequestBody InvitationRequest request);

	@PostMapping("/api/business/invitation-recipients/{id}/resend")
	StaffResponse resend(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id);

	@PostMapping("/api/business/invitation-recipients/{id}/cancel")
	StaffResponse cancel(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id);

	@PostMapping("/api/business/employees/{id}/remove")
	StaffResponse remove(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id);

}
