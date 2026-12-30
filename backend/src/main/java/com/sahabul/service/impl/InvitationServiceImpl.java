package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.account.SessionResponse;
import com.sahabul.dto.staff.AcceptAsPlayerRequest;
import com.sahabul.dto.staff.AcceptInvitationRequest;
import com.sahabul.dto.staff.BlockerResponse;
import com.sahabul.dto.staff.BlockerType;
import com.sahabul.dto.staff.InvitationStep;
import com.sahabul.dto.staff.InvitationStepResponse;
import com.sahabul.dto.staff.VerifyInvitationRequest;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Employee;
import com.sahabul.entity.Invitation;
import com.sahabul.entity.InvitationRecipient;
import com.sahabul.entity.JoinRequest;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.PlayerAd;
import com.sahabul.entity.User;
import com.sahabul.enums.BookingStatus;
import com.sahabul.enums.JoinRequestStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.enums.UserStatus;
import com.sahabul.exception.AppException;
import com.sahabul.exception.BusinessRuleException;
import com.sahabul.exception.ConflictException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.InvalidInputException;
import com.sahabul.exception.UnauthorizedException;
import com.sahabul.repository.BookingRepository;
import com.sahabul.repository.EmployeeRepository;
import com.sahabul.repository.InvitationRecipientRepository;
import com.sahabul.repository.InvitationRepository;
import com.sahabul.repository.JoinRequestRepository;
import com.sahabul.repository.PlayerAdRepository;
import com.sahabul.repository.UserRepository;
import com.sahabul.repository.VerificationCodeRepository;
import com.sahabul.service.interfaces.IInvitationService;
import com.sahabul.service.interfaces.ISessionService;
import com.sahabul.service.schedule.AdRule;
import com.sahabul.util.Emails;
import com.sahabul.validation.ValidPhone;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Her işlem önce davetleri, sonra kullanıcıyı kilitler. {@code noRollbackFor}: hata fırlatılsa da sayılan yanlış
 * deneme veritabanında kalır.
 */
@Service
@RequiredArgsConstructor
@Transactional(noRollbackFor = AppException.class)
public class InvitationServiceImpl implements IInvitationService {

	private final InvitationRepository invitationRepository;

	private final InvitationRecipientRepository recipientRepository;

	private final EmployeeRepository employeeRepository;

	private final UserRepository userRepository;

	private final VerificationCodeRepository verificationCodeRepository;

	private final BookingRepository bookingRepository;

	private final PlayerAdRepository playerAdRepository;

	private final JoinRequestRepository joinRequestRepository;

	private final ISessionService sessionService;

	private final PasswordEncoder passwordEncoder;

	private final Clock clock;

	@Override
	public InvitationStepResponse verify(VerifyInvitationRequest request) {
		String email = Emails.normalize(request.email());
		InvitationRecipient recipient = findByCode(email, request.code());
		User user = userRepository.lockByEmail(email).orElse(null);
		return new InvitationStepResponse(checkAcceptable(recipient, user));
	}

	// Kabul

	@Override
	public SessionResponse accept(AcceptInvitationRequest request) {
		String email = Emails.normalize(request.email());
		InvitationRecipient recipient = findByCode(email, request.code());
		User user = userRepository.lockByEmail(email).orElse(null);
		InvitationStep step = checkAcceptable(recipient, user);
		if (step == InvitationStep.LOGIN) {
			throw new BusinessRuleException(ErrorCode.LOGIN_REQUIRED);
		}
		if (step == InvitationStep.REGISTER) {
			checkPhone(request.phone(), user);
			if (user == null) {
				user = new User();
				user.setEmail(email);
			}
			user.setFullName(recipient.getFullName());
			user.setPhone(request.phone());
			user.setRole(UserRole.EMPLOYEE);
		}

		user.setPasswordHash(passwordEncoder.encode(request.password()));
		user.setStatus(UserStatus.ACTIVE);
		user.setFailedLoginCount(0);
		user.setLockedUntil(null);
		userRepository.save(user);
		verificationCodeRepository.deleteAllOfUser(user.getId());
		hire(recipient, user);
		return sessionService.open(user);
	}

	private void checkPhone(String phone, User user) {
		if (phone == null) {
			throw new InvalidInputException().withField("phone", ValidPhone.MESSAGE);
		}
		if (userRepository.isPhoneTaken(phone, user == null ? null : user.getId())) {
			throw new ConflictException(ErrorCode.PHONE_ALREADY_REGISTERED);
		}
	}

	@Override
	public void acceptAsPlayer(CurrentUser currentUser, AcceptAsPlayerRequest request) {
		String email = userRepository.findEmail(currentUser.userId()).orElseThrow(this::unauthenticated);
		InvitationRecipient recipient = findByCode(email, request.code());
		User user = userRepository.lockById(currentUser.userId()).orElseThrow(this::unauthenticated);
		if (checkAcceptable(recipient, user) != InvitationStep.LOGIN) {
			throw unauthenticated();
		}
		List<BlockerResponse> blockers = findBlockers(user.getId());
		if (!blockers.isEmpty()) {
			throw new ConflictException(ErrorCode.INVITATION_BLOCKED).with("blockers", blockers);
		}

		user.setRole(UserRole.EMPLOYEE);
		user.setReturnsToPlayer(true);
		hire(recipient, user);
		sessionService.closeAll(user.getId());
	}

	private void hire(InvitationRecipient recipient, User user) {
		Instant now = clock.instant();
		recipient.setAcceptedAt(now);

		Employee employee = new Employee();
		employee.setBusiness(recipient.getInvitation().getBusiness());
		employee.setUser(user);
		employee.setInvitationRecipient(recipient);
		employee.setCreatedAt(now);
		employeeRepository.save(employee);
	}

	// Kod ve engeller

	/**
	 * Kodu, e-postanın süresi geçmemiş bütün davetlerinde arar; hiçbiri tutmazsa hepsinde yanlış deneme sayar. Davetler
	 * kilitlendiği için aynı anda gelen denemeler sırayla sayılır.
	 */
	private InvitationRecipient findByCode(String email, String code) {
		List<Long> invitationIds = new ArrayList<>();
		for (Invitation invitation : invitationRepository.lockUnexpiredOf(email, clock.instant())) {
			invitationIds.add(invitation.getId());
		}

		List<InvitationRecipient> tried = new ArrayList<>();
		for (InvitationRecipient recipient : recipientRepository.findNotCancelled(invitationIds, email)) {
			if (recipient.getAttemptCount() >= MAX_WRONG_ATTEMPTS) {
				continue;
			}
			if (passwordEncoder.matches(code, recipient.getCodeHash())) {
				return recipient;
			}
			tried.add(recipient);
		}
		for (InvitationRecipient recipient : tried) {
			recipient.setAttemptCount(recipient.getAttemptCount() + 1);
		}
		throw new BusinessRuleException(ErrorCode.INVALID_CODE);
	}

	/** Yalnız kod doğruysa çağrılır; kodu bilmeyen kişi hesabın durumunu öğrenemez. */
	private InvitationStep checkAcceptable(InvitationRecipient recipient, User user) {
		InvitationStep step = stepOf(user);
		// Hesap önce denetlenir: kabulü iki kez gönderen kişi "Zaten çalışıyorsun" cevabını alır
		if (recipient.getAcceptedAt() != null) {
			throw new BusinessRuleException(ErrorCode.INVALID_CODE);
		}
		Invitation invitation = recipient.getInvitation();
		if (invitation.getBusiness().getOwner().getSuspendedAt() != null) {
			throw new BusinessRuleException(ErrorCode.INVITATION_UNAVAILABLE);
		}
		if (recipientRepository.countAccepted(invitation.getId()) >= invitation.getWantedCount()) {
			throw new ConflictException(ErrorCode.INVITATION_FULL);
		}
		return step;
	}

	private InvitationStep stepOf(User user) {
		if (user == null) {
			return InvitationStep.REGISTER;
		}
		if (user.getSuspendedAt() != null) {
			throw new BusinessRuleException(ErrorCode.ACCOUNT_SUSPENDED);
		}
		if (user.getStatus() == UserStatus.UNVERIFIED) {
			return InvitationStep.REGISTER;
		}
		if (user.getStatus() == UserStatus.PASSIVE) {
			return InvitationStep.SET_PASSWORD;
		}
		return switch (user.getRole()) {
			case PLAYER -> InvitationStep.LOGIN;
			case OWNER -> throw new BusinessRuleException(ErrorCode.OWNER_CANNOT_JOIN);
			case ADMIN -> throw new BusinessRuleException(ErrorCode.ADMIN_CANNOT_JOIN);
			case EMPLOYEE -> throw new BusinessRuleException(ErrorCode.ALREADY_WORKING);
		};
	}

	/** Oyuncu kilitlendikten sonra çağrılır; o sırada yeni ayırma veya istek kaydedilemez. */
	private List<BlockerResponse> findBlockers(Long playerId) {
		Instant now = clock.instant();
		Instant earliestMatch = AdRule.earliestMatch(now);
		List<BlockerResponse> blockers = new ArrayList<>();
		for (Booking booking : bookingRepository.findBlockersOf(playerId, now)) {
			boolean held = booking.getStatus() == BookingStatus.HELD;
			blockers.add(toBlocker(held ? BlockerType.HOLD : BlockerType.BOOKING, booking));
		}
		for (PlayerAd ad : playerAdRepository.findOpenOf(playerId, earliestMatch)) {
			blockers.add(toBlocker(BlockerType.AD, ad.getBooking()));
		}
		for (JoinRequest request : joinRequestRepository.findBlockersOf(playerId, earliestMatch, now)) {
			boolean pending = request.getStatus() == JoinRequestStatus.PENDING;
			blockers.add(toBlocker(pending ? BlockerType.JOIN_REQUEST : BlockerType.PARTICIPATION,
					request.getAd().getBooking()));
		}
		blockers.sort(Comparator.comparing(BlockerResponse::startsAt));
		return blockers;
	}

	private BlockerResponse toBlocker(BlockerType type, Booking booking) {
		Pitch pitch = booking.getPitch();
		return new BlockerResponse(type, pitch.getBusiness().getName(), pitch.getName(), booking.getStartsAt());
	}

	private UnauthorizedException unauthenticated() {
		return new UnauthorizedException(ErrorCode.UNAUTHENTICATED);
	}

}
