package com.sahabul.service.interfaces;

import com.sahabul.dto.account.ConfirmResetRequest;
import com.sahabul.dto.account.RequestResetRequest;
import com.sahabul.dto.account.VerifyResetRequest;

public interface IPasswordResetService {

	/** Hesabı arama ve kod gönderme arka planda yapılır; çağıran sonucu öğrenemez (FR-05). */
	void requestCode(RequestResetRequest request);

	/** Kodu yalnız kontrol eder; kod sonraki adımda yeniden kullanılır. */
	void verify(VerifyResetRequest request);

	/** Kodu yeniden kontrol eder, parolayı değiştirir, kilidi kaldırır ve bütün oturumları kapatır. */
	void confirm(ConfirmResetRequest request);

}
