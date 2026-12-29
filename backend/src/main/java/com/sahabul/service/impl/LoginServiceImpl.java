package com.sahabul.service.impl;

import com.sahabul.dto.account.LoginRequest;
import com.sahabul.dto.account.SessionResponse;
import com.sahabul.entity.User;
import com.sahabul.enums.UserStatus;
import com.sahabul.exception.AppException;
import com.sahabul.exception.BusinessRuleException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.repository.UserRepository;
import com.sahabul.service.interfaces.ILoginService;
import com.sahabul.service.interfaces.ISessionService;
import com.sahabul.util.Emails;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LoginServiceImpl implements ILoginService {

	private static final int MAX_WRONG_ATTEMPTS = 5;

	private static final Duration LOCK_DURATION = Duration.ofMinutes(15);

	/** Hiçbir hesaba ait olmayan, rastgele bir metnin BCrypt özeti. */
	private static final String UNKNOWN_USER_HASH = "$2a$10$GD4zlFIvhZqrugIgU3ev5O86sHeXpw6w/dT7BbsPYa7hIsHTHY8ky";

	private final UserRepository userRepository;

	private final ISessionService sessionService;

	private final PasswordEncoder passwordEncoder;

	private final Clock clock;

	/** {@code noRollbackFor}: hata fırlatılsa da sayılan yanlış deneme veritabanında kalır. */
	@Override
	@Transactional(noRollbackFor = AppException.class)
	public SessionResponse login(LoginRequest request) {
		User user = userRepository.lockByEmail(Emails.normalize(request.email())).orElse(null);
		if (user == null) {
			// Karşılaştırma yine yapılır; yoksa hızlı gelen cevap e-postanın kayıtlı olmadığını belli ederdi
			passwordEncoder.matches(request.password(), UNKNOWN_USER_HASH);
			throw new BusinessRuleException(ErrorCode.INVALID_CREDENTIALS);
		}

		Instant now = clock.instant();
		if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
			throw new BusinessRuleException(ErrorCode.ACCOUNT_LOCKED);
		}
		if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
			throw new BusinessRuleException(countWrongAttempt(user, now));
		}

		user.setFailedLoginCount(0);
		user.setLockedUntil(null);
		checkAccountIsOpen(user);
		return sessionService.open(user);
	}

	/** Yanlış denemeyi sayar, 5. denemede hesabı kilitler; cevaba yazılacak kodu döndürür. */
	private ErrorCode countWrongAttempt(User user, Instant now) {
		int wrongAttempts = user.getFailedLoginCount() + 1;
		if (wrongAttempts < MAX_WRONG_ATTEMPTS) {
			user.setFailedLoginCount(wrongAttempts);
			return ErrorCode.INVALID_CREDENTIALS;
		}
		user.setFailedLoginCount(0);
		user.setLockedUntil(now.plus(LOCK_DURATION));
		return ErrorCode.ACCOUNT_LOCKED;
	}

	/** Yalnız parola doğruysa çağrılır; parolayı bilmeyen kişi hesabın durumunu öğrenemez. */
	private void checkAccountIsOpen(User user) {
		if (user.getSuspendedAt() != null) {
			throw new BusinessRuleException(ErrorCode.ACCOUNT_SUSPENDED);
		}
		if (user.getStatus() == UserStatus.UNVERIFIED) {
			throw new BusinessRuleException(ErrorCode.ACCOUNT_UNVERIFIED);
		}
		if (user.getStatus() == UserStatus.PASSIVE) {
			throw new BusinessRuleException(ErrorCode.ACCOUNT_PASSIVE);
		}
	}

}
