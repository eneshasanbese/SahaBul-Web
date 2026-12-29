package com.sahabul.controller.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.controller.interfaces.IAuthController;
import com.sahabul.dto.account.CodeSentResponse;
import com.sahabul.dto.account.ConfirmResetRequest;
import com.sahabul.dto.account.LoginRequest;
import com.sahabul.dto.account.RegisterRequest;
import com.sahabul.dto.account.RequestResetRequest;
import com.sahabul.dto.account.SessionResponse;
import com.sahabul.dto.account.VerifyRegistrationRequest;
import com.sahabul.dto.account.VerifyResetRequest;
import com.sahabul.service.interfaces.ILoginService;
import com.sahabul.service.interfaces.IPasswordResetService;
import com.sahabul.service.interfaces.IRegistrationService;
import com.sahabul.service.interfaces.ISessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AuthControllerImpl implements IAuthController {

	private final IRegistrationService registrationService;

	private final ILoginService loginService;

	private final ISessionService sessionService;

	private final IPasswordResetService passwordResetService;

	@Override
	public CodeSentResponse register(RegisterRequest request) {
		return registrationService.register(request);
	}

	@Override
	public SessionResponse verifyRegistration(VerifyRegistrationRequest request) {
		return registrationService.verify(request);
	}

	@Override
	public SessionResponse login(LoginRequest request) {
		return loginService.login(request);
	}

	@Override
	public void logout(CurrentUser currentUser) {
		sessionService.close(currentUser.sessionId());
	}

	@Override
	public void requestReset(RequestResetRequest request) {
		passwordResetService.requestCode(request);
	}

	@Override
	public void verifyReset(VerifyResetRequest request) {
		passwordResetService.verify(request);
	}

	@Override
	public void confirmReset(ConfirmResetRequest request) {
		passwordResetService.confirm(request);
	}

}
