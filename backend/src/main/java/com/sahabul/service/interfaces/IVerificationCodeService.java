package com.sahabul.service.interfaces;

import com.sahabul.entity.User;
import com.sahabul.entity.VerificationCode;
import com.sahabul.enums.CodePurpose;

/**
 * E-postayla gönderilen kodların ortak kuralları (FR-04). Bütün metotlar, kullanıcının satırını
 * kilitlemiş bir transaction'ın içinden çağrılır.
 */
public interface IVerificationCodeService {

	/** Yeni kod en çok bu kadar saniyede bir istenebilir. */
	int RESEND_WAIT_SECONDS = 60;

	/** Kullanıcının bu amaçla bekleyen kod satırını bulur, yoksa henüz kaydedilmemiş yeni bir satır verir. */
	VerificationCode findOrCreate(User user, CodePurpose purpose);

	/** Yeni kod istenebilmesine kalan saniye; beklemek gerekmiyorsa 0. */
	long secondsUntilResend(VerificationCode code);

	/** Satıra yeni kod yazar ve kaydeder. Kodun kendisi yalnız burada döner; veritabanında özeti durur. */
	String renew(VerificationCode code);

	/** E-posta gönderilemeyince beklemeyi kaldırır; kişi hemen yeni kod isteyebilir. */
	void allowResend(User user, CodePurpose purpose);

	/** Yazılan kod doğruysa satırını döndürür. Yanlışsa denemeyi sayar ve {@code INVALID_CODE} fırlatır. */
	VerificationCode check(User user, CodePurpose purpose, String typedCode);

	/** Kullanılmış kodu siler. */
	void delete(VerificationCode code);

}
