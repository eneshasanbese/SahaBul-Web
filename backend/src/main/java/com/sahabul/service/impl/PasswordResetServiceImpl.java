package com.sahabul.service.impl;

import com.sahabul.dto.account.ConfirmResetRequest;
import com.sahabul.dto.account.RequestResetRequest;
import com.sahabul.dto.account.VerifyResetRequest;
import com.sahabul.entity.User;
import com.sahabul.entity.VerificationCode;
import com.sahabul.enums.CodePurpose;
import com.sahabul.enums.UserStatus;
import com.sahabul.exception.AppException;
import com.sahabul.exception.BusinessRuleException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.repository.UserRepository;
import com.sahabul.service.interfaces.IMailService;
import com.sahabul.service.interfaces.IPasswordResetService;
import com.sahabul.service.interfaces.ISessionService;
import com.sahabul.service.interfaces.IVerificationCodeService;
import com.sahabul.util.Emails;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskExecutor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordResetServiceImpl implements IPasswordResetService {

	private static final CodePurpose PURPOSE = CodePurpose.PASSWORD_RESET;

	private static final String MAIL_SUBJECT = "SahaBul parola sıfırlama kodun";

	private static final String MAIL_TEXT = """
			Merhaba,

			Parolanı sıfırlamak için kodun: %s

			Kod 10 dakika geçerlidir. Bunu sen istemediysen bu e-postayı dikkate alma; parolan değişmez.""";

	private final UserRepository userRepository;

	private final IVerificationCodeService codeService;

	private final ISessionService sessionService;

	private final IMailService mailService;

	private final PasswordEncoder passwordEncoder;

	private final TransactionTemplate transactions;

	/** Spring'in arka plan işleri için hazırladığı bean; alanın adı bean'in adıyla aynı olmalıdır. */
	private final TaskExecutor applicationTaskExecutor;

	// 1. adım: kod isteme

	@Override
	public void requestCode(RequestResetRequest request) {
		String email = Emails.normalize(request.email());
		applicationTaskExecutor.execute(() -> sendCode(email));
	}

	private void sendCode(String email) {
		try {
			String code = transactions.execute(transaction -> prepareCode(email));
			if (code != null) {
				mailService.send(email, MAIL_SUBJECT, MAIL_TEXT.formatted(code));
			}
		} catch (RuntimeException exception) {
			// Cevap çoktan döndü; hata kullanıcıya bildirilmez
			log.error("Parola sıfırlama kodu gönderilemedi", exception);
		}
	}

	/** Kod gönderilmeyecekse {@code null}: hesap yok, e-postası doğrulanmamış veya 60 saniye dolmamış. */
	private String prepareCode(String email) {
		User user = userRepository.lockByEmail(email).orElse(null);
		if (user == null || user.getStatus() == UserStatus.UNVERIFIED) {
			return null;
		}
		VerificationCode code = codeService.findOrCreate(user, PURPOSE);
		if (codeService.secondsUntilResend(code) > 0) {
			return null;
		}
		return codeService.renew(code);
	}

	// 2. ve 3. adım: kod ve yeni parola

	/** {@code noRollbackFor}: hata fırlatılsa da sayılan yanlış deneme veritabanında kalır. */
	@Override
	@Transactional(noRollbackFor = AppException.class)
	public void verify(VerifyResetRequest request) {
		User user = lockUser(request.email());
		codeService.check(user, PURPOSE, request.code());
	}

	@Override
	@Transactional(noRollbackFor = AppException.class)
	public void confirm(ConfirmResetRequest request) {
		User user = lockUser(request.email());
		VerificationCode code = codeService.check(user, PURPOSE, request.code());

		user.setPasswordHash(passwordEncoder.encode(request.password()));
		user.setFailedLoginCount(0);
		user.setLockedUntil(null);
		codeService.delete(code);
		sessionService.closeAll(user.getId());
	}

	private User lockUser(String email) {
		return userRepository.lockByEmail(Emails.normalize(email))
				.orElseThrow(() -> new BusinessRuleException(ErrorCode.INVALID_CODE));
	}

}
