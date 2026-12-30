package com.sahabul.controller.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.controller.interfaces.IStaffController;
import com.sahabul.dto.staff.InvitationRequest;
import com.sahabul.dto.staff.StaffResponse;
import com.sahabul.service.interfaces.IStaffService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class StaffControllerImpl implements IStaffController {

	private final IStaffService staffService;

	@Override
	public StaffResponse get(CurrentUser currentUser) {
		return staffService.get(currentUser);
	}

	@Override
	public StaffResponse invite(CurrentUser currentUser, InvitationRequest request) {
		return staffService.invite(currentUser, request);
	}

	@Override
	public StaffResponse resend(CurrentUser currentUser, Long id) {
		return staffService.resend(currentUser, id);
	}

	@Override
	public StaffResponse cancel(CurrentUser currentUser, Long id) {
		return staffService.cancel(currentUser, id);
	}

	@Override
	public StaffResponse remove(CurrentUser currentUser, Long id) {
		return staffService.remove(currentUser, id);
	}

}
