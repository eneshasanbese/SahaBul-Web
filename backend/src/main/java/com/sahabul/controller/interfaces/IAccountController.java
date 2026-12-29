package com.sahabul.controller.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.account.AccountResponse;
import com.sahabul.dto.account.ChangeNameRequest;
import com.sahabul.dto.account.ChangePasswordRequest;
import com.sahabul.dto.account.ChangePhoneRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;

public interface IAccountController {

	@GetMapping("/api/account")
	AccountResponse get(@AuthenticationPrincipal CurrentUser currentUser);

	@PutMapping("/api/account/name")
	AccountResponse changeName(@AuthenticationPrincipal CurrentUser currentUser,
			@Valid @RequestBody ChangeNameRequest request);

	@PutMapping("/api/account/phone")
	AccountResponse changePhone(@AuthenticationPrincipal CurrentUser currentUser,
			@Valid @RequestBody ChangePhoneRequest request);

	@PutMapping("/api/account/password")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void changePassword(@AuthenticationPrincipal CurrentUser currentUser,
			@Valid @RequestBody ChangePasswordRequest request);

}
