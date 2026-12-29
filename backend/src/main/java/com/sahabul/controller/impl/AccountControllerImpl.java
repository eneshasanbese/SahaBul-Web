package com.sahabul.controller.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.controller.interfaces.IAccountController;
import com.sahabul.dto.account.AccountResponse;
import com.sahabul.dto.account.ChangeNameRequest;
import com.sahabul.dto.account.ChangePasswordRequest;
import com.sahabul.dto.account.ChangePhoneRequest;
import com.sahabul.service.interfaces.IAccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AccountControllerImpl implements IAccountController {

	private final IAccountService accountService;

	@Override
	public AccountResponse get(CurrentUser currentUser) {
		return accountService.get(currentUser);
	}

	@Override
	public AccountResponse changeName(CurrentUser currentUser, ChangeNameRequest request) {
		return accountService.changeName(currentUser, request);
	}

	@Override
	public AccountResponse changePhone(CurrentUser currentUser, ChangePhoneRequest request) {
		return accountService.changePhone(currentUser, request);
	}

	@Override
	public void changePassword(CurrentUser currentUser, ChangePasswordRequest request) {
		accountService.changePassword(currentUser, request);
	}

}
