package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import java.util.Optional;

public interface ISessionService {

	/** Anahtarın sahibini bulur; oturum veya hesap geçerli değilse boş döner. */
	Optional<CurrentUser> authenticate(String token);

}
