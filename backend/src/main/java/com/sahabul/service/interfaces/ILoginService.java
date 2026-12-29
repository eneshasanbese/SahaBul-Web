package com.sahabul.service.interfaces;

import com.sahabul.dto.account.LoginRequest;
import com.sahabul.dto.account.SessionResponse;

public interface ILoginService {

	/** Parola doğruysa ve hesap açıksa oturum başlatır; 5 yanlış parolada girişi 15 dakika kilitler. */
	SessionResponse login(LoginRequest request);

}
