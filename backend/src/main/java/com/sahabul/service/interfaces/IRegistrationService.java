package com.sahabul.service.interfaces;

import com.sahabul.dto.account.CodeSentResponse;
import com.sahabul.dto.account.RegisterRequest;
import com.sahabul.dto.account.SessionResponse;
import com.sahabul.dto.account.VerifyRegistrationRequest;

public interface IRegistrationService {

	/** Bilgileri saklar ve e-postaya kod gönderir. Yeni kod istemek de budur: aynı bilgilerle yeniden çağrılır. */
	CodeSentResponse register(RegisterRequest request);

	/** Kod ve parola doğruysa hesabı açar ve oturum başlatır. */
	SessionResponse verify(VerifyRegistrationRequest request);

}
