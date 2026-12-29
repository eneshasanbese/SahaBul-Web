package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.account.AccountResponse;
import com.sahabul.dto.account.ChangeNameRequest;
import com.sahabul.dto.account.ChangePasswordRequest;
import com.sahabul.dto.account.ChangePhoneRequest;
import com.sahabul.entity.User;

public interface IAccountService {

	AccountResponse get(CurrentUser currentUser);

	AccountResponse changeName(CurrentUser currentUser, ChangeNameRequest request);

	AccountResponse changePhone(CurrentUser currentUser, ChangePhoneRequest request);

	/** Mevcut parola doğruysa parolayı değiştirir; açık oturumlar kapanmaz. */
	void changePassword(CurrentUser currentUser, ChangePasswordRequest request);

	/** Kullanıcının uygulamaya gönderilen bilgileri. */
	AccountResponse toResponse(User user);

}
