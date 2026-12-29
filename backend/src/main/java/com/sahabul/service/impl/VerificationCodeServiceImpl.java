package com.sahabul.service.impl;

import com.sahabul.auth.OneTimeCodes;
import com.sahabul.entity.User;
import com.sahabul.entity.VerificationCode;
import com.sahabul.enums.CodePurpose;
import com.sahabul.exception.AppException;
import com.sahabul.exception.BusinessRuleException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.repository.VerificationCodeRepository;
import com.sahabul.service.interfaces.IVerificationCodeService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** {@code noRollbackFor}: hata fırlatılsa da sayılan yanlış deneme veritabanında kalır. */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY, noRollbackFor = AppException.class)
public class VerificationCodeServiceImpl implements IVerificationCodeService {

	private static final Duration VALIDITY = Duration.ofMinutes(10);

	private static final Duration RESEND_WAIT = Duration.ofSeconds(RESEND_WAIT_SECONDS);

	private static final int MAX_WRONG_ATTEMPTS = 5;

	private final VerificationCodeRepository codeRepository;

	private final PasswordEncoder passwordEncoder;

	private final Clock clock;

	@Override
	public VerificationCode findOrCreate(User user, CodePurpose purpose) {
		Optional<VerificationCode> found = codeRepository.lockByUserAndPurpose(user, purpose);
		if (found.isPresent()) {
			return found.get();
		}
		VerificationCode code = new VerificationCode();
		code.setUser(user);
		code.setPurpose(purpose);
		return code;
	}

	@Override
	public long secondsUntilResend(VerificationCode code) {
		// Satır yeniyse henüz kod gönderilmemiştir
		if (code.getCreatedAt() == null) {
			return 0;
		}
		Duration remaining = Duration.between(clock.instant(), code.getCreatedAt().plus(RESEND_WAIT));
		// Yukarı yuvarlanır: kişi 0 görünce kod gerçekten istenebilmelidir
		return Math.max(0, remaining.plusMillis(999).toSeconds());
	}

	@Override
	public String renew(VerificationCode code) {
		String plainCode = OneTimeCodes.generate();
		Instant now = clock.instant();
		code.setCodeHash(passwordEncoder.encode(plainCode));
		code.setAttemptCount(0);
		code.setCreatedAt(now);
		code.setExpiresAt(now.plus(VALIDITY));
		codeRepository.save(code);
		return plainCode;
	}

	@Override
	public void allowResend(User user, CodePurpose purpose) {
		codeRepository.lockByUserAndPurpose(user, purpose)
				.ifPresent(code -> code.setCreatedAt(clock.instant().minus(RESEND_WAIT)));
	}

	@Override
	public VerificationCode check(User user, CodePurpose purpose, String typedCode) {
		VerificationCode code = codeRepository.lockByUserAndPurpose(user, purpose)
				.orElseThrow(() -> new BusinessRuleException(ErrorCode.INVALID_CODE));
		boolean expired = !code.getExpiresAt().isAfter(clock.instant());
		if (expired || code.getAttemptCount() >= MAX_WRONG_ATTEMPTS) {
			throw new BusinessRuleException(ErrorCode.INVALID_CODE);
		}
		if (!passwordEncoder.matches(typedCode, code.getCodeHash())) {
			code.setAttemptCount(code.getAttemptCount() + 1);
			throw new BusinessRuleException(ErrorCode.INVALID_CODE);
		}
		return code;
	}

	@Override
	public void delete(VerificationCode code) {
		codeRepository.delete(code);
	}

}
