package com.sahabul.service.impl;

import com.sahabul.dto.account.CodeSentResponse;
import com.sahabul.dto.account.RegisterRequest;
import com.sahabul.dto.account.SessionResponse;
import com.sahabul.dto.account.VerifyRegistrationRequest;
import com.sahabul.entity.User;
import com.sahabul.entity.VerificationCode;
import com.sahabul.enums.CodePurpose;
import com.sahabul.enums.UserStatus;
import com.sahabul.exception.AppException;
import com.sahabul.exception.BusinessRuleException;
import com.sahabul.exception.ConflictException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.MailDeliveryException;
import com.sahabul.repository.UserRepository;
import com.sahabul.service.interfaces.IMailService;
import com.sahabul.service.interfaces.IRegistrationService;
import com.sahabul.service.interfaces.ISessionService;
import com.sahabul.service.interfaces.IVerificationCodeService;
import com.sahabul.util.Emails;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class RegistrationServiceImpl implements IRegistrationService {

	private static final CodePurpose PURPOSE = CodePurpose.EMAIL_VERIFICATION;

	private static final String MAIL_SUBJECT = "SahaBul doğrulama kodun";

	private static final String MAIL_TEXT = """
			Merhaba,

			SahaBul kaydını tamamlamak için kodun: %s

			Kod 10 dakika geçerlidir. Bu kaydı sen yapmadıysan bu e-postayı dikkate alma.""";

	private final UserRepository userRepository;

	private final IVerificationCodeService codeService;

	private final ISessionService sessionService;

	private final IMailService mailService;

	private final PasswordEncoder passwordEncoder;

	private final TransactionTemplate transactions;

	/** Transaction'ın sonucu. Bekleme sürüyorsa yeni kod üretilmez, {@code code} {@code null} olur. */
	private record PreparedCode(User user, String code, long resendAfterSeconds) {
	}

	// Kayıt

	/** E-posta sunucusu beklenirken veritabanı satırı kilitli kalmasın diye e-posta transaction'dan sonra gönderilir. */
	@Override
	public CodeSentResponse register(RegisterRequest request) {
		String passwordHash = passwordEncoder.encode(request.password());
		PreparedCode prepared = transactions.execute(transaction -> saveAndPrepareCode(request, passwordHash));
		if (prepared.code() != null) {
			sendCode(prepared.user(), prepared.code());
		}
		return new CodeSentResponse(prepared.resendAfterSeconds());
	}

	private PreparedCode saveAndPrepareCode(RegisterRequest request, String passwordHash) {
		String email = Emails.normalize(request.email());
		User user = userRepository.lockByEmail(email).orElse(null);
		checkConflicts(user, request.phone());

		VerificationCode code;
		if (user != null && user.getStatus() == UserStatus.PASSIVE) {
			// Pasif hesap kod doğrulanana kadar değişmez; yeni bilgiler kodun satırında bekler
			code = codeService.findOrCreate(user, PURPOSE);
			code.setPendingFullName(request.fullName().trim());
			code.setPendingPhone(request.phone());
			code.setPendingPasswordHash(passwordHash);
			code.setPendingRole(request.role());
		} else {
			if (user == null) {
				user = new User();
				user.setEmail(email);
				user.setStatus(UserStatus.UNVERIFIED);
			}
			user.setFullName(request.fullName().trim());
			user.setPhone(request.phone());
			user.setPasswordHash(passwordHash);
			user.setRole(request.role());
			userRepository.save(user);
			code = codeService.findOrCreate(user, PURPOSE);
		}

		long remainingSeconds = codeService.secondsUntilResend(code);
		if (remainingSeconds > 0) {
			return new PreparedCode(user, null, remainingSeconds);
		}
		return new PreparedCode(user, codeService.renew(code), IVerificationCodeService.RESEND_WAIT_SECONDS);
	}

	/** Dolu e-posta ve telefonun ikisi de tek cevapta bildirilir. */
	private void checkConflicts(User user, String phone) {
		boolean emailTaken = user != null
				&& (user.getStatus() == UserStatus.ACTIVE || user.getSuspendedAt() != null);
		// Pasif hesabın sahibi kendi numarasıyla yeniden kaydolabilir
		Long exceptUserId = user == null || emailTaken ? null : user.getId();
		boolean phoneTaken = userRepository.isPhoneTaken(phone, exceptUserId);

		if (emailTaken && phoneTaken) {
			throw new ConflictException(ErrorCode.EMAIL_ALREADY_REGISTERED)
					.withFieldOf(ErrorCode.PHONE_ALREADY_REGISTERED);
		}
		if (emailTaken) {
			throw new ConflictException(ErrorCode.EMAIL_ALREADY_REGISTERED);
		}
		if (phoneTaken) {
			throw new ConflictException(ErrorCode.PHONE_ALREADY_REGISTERED);
		}
	}

	private void sendCode(User user, String code) {
		try {
			mailService.send(user.getEmail(), MAIL_SUBJECT, MAIL_TEXT.formatted(code));
		} catch (MailDeliveryException exception) {
			log.error("Kayıt kodu gönderilemedi", exception);
			transactions.executeWithoutResult(transaction -> codeService.allowResend(user, PURPOSE));
			throw new BusinessRuleException(ErrorCode.EMAIL_NOT_SENT);
		}
	}

	// Kodun doğrulanması

	/** {@code noRollbackFor}: hata fırlatılsa da sayılan yanlış deneme veritabanında kalır. */
	@Override
	@Transactional(noRollbackFor = AppException.class)
	public SessionResponse verify(VerifyRegistrationRequest request) {
		User user = userRepository.lockByEmail(Emails.normalize(request.email())).orElse(null);
		if (user == null || user.getStatus() == UserStatus.ACTIVE || user.getSuspendedAt() != null) {
			throw new BusinessRuleException(ErrorCode.INVALID_CODE);
		}

		VerificationCode code = codeService.check(user, PURPOSE, request.code());
		boolean passive = user.getStatus() == UserStatus.PASSIVE;
		String passwordHash = passive ? code.getPendingPasswordHash() : user.getPasswordHash();
		if (!passwordEncoder.matches(request.password(), passwordHash)) {
			throw new BusinessRuleException(ErrorCode.INVALID_CODE);
		}
		// Numara, kod beklenirken başka hesapta doğrulanmış olabilir
		String phone = passive ? code.getPendingPhone() : user.getPhone();
		if (userRepository.isPhoneTaken(phone, user.getId())) {
			throw new ConflictException(ErrorCode.PHONE_ALREADY_REGISTERED);
		}

		if (passive) {
			user.setFullName(code.getPendingFullName());
			user.setPhone(phone);
			user.setPasswordHash(passwordHash);
			user.setRole(code.getPendingRole());
		}
		user.setStatus(UserStatus.ACTIVE);
		user.setFailedLoginCount(0);
		user.setLockedUntil(null);
		codeService.delete(code);
		return sessionService.open(user);
	}

}
