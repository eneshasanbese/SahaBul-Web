package com.sahabul.controller.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.account.CodeSentResponse;
import com.sahabul.dto.account.ConfirmResetRequest;
import com.sahabul.dto.account.LoginRequest;
import com.sahabul.dto.account.RegisterRequest;
import com.sahabul.dto.account.RequestResetRequest;
import com.sahabul.dto.account.SessionResponse;
import com.sahabul.dto.account.VerifyRegistrationRequest;
import com.sahabul.dto.account.VerifyResetRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;

public interface IAuthController {

	@PostMapping("/api/auth/register")
	CodeSentResponse register(@Valid @RequestBody RegisterRequest request);

	@PostMapping("/api/auth/register/verify")
	SessionResponse verifyRegistration(@Valid @RequestBody VerifyRegistrationRequest request);

	@PostMapping("/api/auth/login")
	SessionResponse login(@Valid @RequestBody LoginRequest request);

	@PostMapping("/api/auth/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void logout(@AuthenticationPrincipal CurrentUser currentUser);

	@PostMapping("/api/auth/password-reset")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void requestReset(@Valid @RequestBody RequestResetRequest request);

	@PostMapping("/api/auth/password-reset/verify")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void verifyReset(@Valid @RequestBody VerifyResetRequest request);

	@PostMapping("/api/auth/password-reset/confirm")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void confirmReset(@Valid @RequestBody ConfirmResetRequest request);

}
