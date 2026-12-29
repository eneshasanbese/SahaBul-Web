package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.account.SessionResponse;
import com.sahabul.entity.User;
import java.util.Optional;

public interface ISessionService {

	/** Anahtarın sahibini bulur; oturum veya hesap geçerli değilse boş döner. */
	Optional<CurrentUser> authenticate(String token);

	/** Yeni oturum açar; anahtar yalnız bu cevapta yazar, sonradan okunamaz. */
	SessionResponse open(User user);

	void close(Long sessionId);

	/** Kullanıcının bütün telefonlardaki oturumlarını kapatır. */
	void closeAll(Long userId);

}
