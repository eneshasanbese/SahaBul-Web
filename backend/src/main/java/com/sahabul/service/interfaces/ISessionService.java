package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.account.SessionResponse;
import com.sahabul.entity.User;
import java.util.Collection;
import java.util.Optional;

public interface ISessionService {

	/** Anahtarın sahibini bulur; oturum veya hesap geçerli değilse boş döner. */
	Optional<CurrentUser> authenticate(String token);

	/** Yeni oturum açar; anahtar yalnız bu cevapta yazar, sonradan okunamaz. */
	SessionResponse open(User user);

	void close(Long sessionId);

	/** Kullanıcının bütün telefonlardaki oturumlarını kapatır. */
	void closeAll(Long userId);

	/** Telefonun FCM anahtarını oturuma yazar; anahtar başka oturumdaysa oradan silinir. */
	void setDeviceToken(Long sessionId, String token);

	/** Artık geçersiz olan anahtarları oturumlardan siler; oturumlar açık kalır. */
	void clearDeviceTokens(Collection<String> tokens);

}
