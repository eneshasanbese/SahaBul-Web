package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.auth.OneTimeCodes;
import com.sahabul.dto.staff.EmployeeResponse;
import com.sahabul.dto.staff.InvitationRequest;
import com.sahabul.dto.staff.InvitationResponse;
import com.sahabul.dto.staff.InvitationStatus;
import com.sahabul.dto.staff.InvitedPersonRequest;
import com.sahabul.dto.staff.RecipientResponse;
import com.sahabul.dto.staff.RecipientStatus;
import com.sahabul.dto.staff.StaffResponse;
import com.sahabul.entity.Business;
import com.sahabul.entity.Employee;
import com.sahabul.entity.Invitation;
import com.sahabul.entity.InvitationRecipient;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.enums.UserStatus;
import com.sahabul.exception.AppException;
import com.sahabul.exception.BusinessRuleException;
import com.sahabul.exception.ConflictException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.InvalidInputException;
import com.sahabul.exception.NotFoundException;
import com.sahabul.repository.BusinessRepository;
import com.sahabul.repository.EmployeeRepository;
import com.sahabul.repository.InvitationRecipientRepository;
import com.sahabul.repository.InvitationRepository;
import com.sahabul.repository.UserRepository;
import com.sahabul.service.impl.InvitationMails.InvitationCode;
import com.sahabul.service.interfaces.IBusinessAccessService;
import com.sahabul.service.interfaces.IInvitationService;
import com.sahabul.service.interfaces.ISessionService;
import com.sahabul.service.interfaces.IStaffService;
import com.sahabul.util.Emails;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
public class StaffServiceImpl implements IStaffService {

	private static final Duration VALIDITY = Duration.ofDays(7);

	private final IBusinessAccessService businessAccessService;

	private final ISessionService sessionService;

	private final InvitationMails invitationMails;

	private final BusinessRepository businessRepository;

	private final InvitationRepository invitationRepository;

	private final InvitationRecipientRepository recipientRepository;

	private final EmployeeRepository employeeRepository;

	private final UserRepository userRepository;

	private final PasswordEncoder passwordEncoder;

	private final TransactionTemplate transactions;

	private final Clock clock;

	/** Kaydedilmiş davetin, e-posta için transaction'dan sonra da gereken bilgileri. */
	private record SavedInvitation(Long id, String businessName, Instant expiresAt) {
	}

	/** Yeni kodu kaydedilmiş kişi ve daveti. */
	private record RenewedCode(SavedInvitation invitation, InvitationCode code) {
	}

	@Override
	@Transactional(readOnly = true)
	public StaffResponse get(CurrentUser currentUser) {
		return toStaff(businessAccessService.businessId(currentUser));
	}

	// Davet

	/** E-posta sunucusu beklenirken davet kilitli kalmasın diye metodun tamamı tek transaction değildir. */
	@Override
	public StaffResponse invite(CurrentUser currentUser, InvitationRequest request) {
		Long businessId = businessAccessService.businessId(currentUser);
		checkPeople(businessId, request);

		List<InvitationCode> codes = new ArrayList<>();
		for (InvitedPersonRequest person : request.people()) {
			codes.add(newCode(person.fullName(), Emails.normalize(person.email())));
		}
		SavedInvitation invitation = transactions
				.execute(transaction -> save(businessId, request.wantedCount(), codes));

		List<InvitationCode> sentCodes = invitationMails.send(invitation.businessName(), invitation.expiresAt(), codes);
		if (sentCodes.isEmpty()) {
			boolean deleted = transactions.execute(transaction -> deleteUnlessAccepted(invitation.id()));
			if (deleted) {
				throw new BusinessRuleException(ErrorCode.INVITATION_NOT_SENT);
			}
		} else {
			markAsSent(invitation.id(), sentCodes);
		}
		return transactions.execute(transaction -> toStaff(businessId));
	}

	/** Aranan sayının ve yinelenen e-postaların hatası tek cevapta döner. */
	private void checkPeople(Long businessId, InvitationRequest request) {
		AppException invalidInput = new InvalidInputException();
		if (request.wantedCount() > request.people().size()) {
			invalidInput.withField("wantedCount", "Aradığın sayı, davet ettiğin kişi sayısından fazla olamaz.");
		}
		Set<String> emails = new HashSet<>();
		for (int i = 0; i < request.people().size(); i++) {
			if (!emails.add(Emails.normalize(request.people().get(i).email()))) {
				invalidInput.withField(emailField(i), "Bu e-posta listede iki kez var.");
			}
		}
		if (!invalidInput.getFieldErrors().isEmpty()) {
			throw invalidInput;
		}

		Set<String> employeeEmails = new HashSet<>();
		for (Employee employee : employeeRepository.findCurrent(businessId)) {
			employeeEmails.add(employee.getUser().getEmail());
		}
		AppException alreadyEmployee = new ConflictException(ErrorCode.ALREADY_EMPLOYEE);
		for (int i = 0; i < request.people().size(); i++) {
			if (employeeEmails.contains(Emails.normalize(request.people().get(i).email()))) {
				alreadyEmployee.withField(emailField(i), ErrorCode.ALREADY_EMPLOYEE.getDetail());
			}
		}
		if (!alreadyEmployee.getFieldErrors().isEmpty()) {
			throw alreadyEmployee;
		}
	}

	private String emailField(int index) {
		return "people[" + index + "].email";
	}

	/** Özetin hesabı uzun sürer; bu yüzden transaction'dan önce çağrılır. */
	private InvitationCode newCode(String fullName, String email) {
		String code = OneTimeCodes.generate();
		return new InvitationCode(fullName, email, code, passwordEncoder.encode(code));
	}

	private SavedInvitation save(Long businessId, int wantedCount, List<InvitationCode> codes) {
		Business business = businessRepository.findById(businessId).orElseThrow();
		Instant now = clock.instant();

		Invitation invitation = new Invitation();
		invitation.setBusiness(business);
		invitation.setWantedCount(wantedCount);
		invitation.setCreatedAt(now);
		invitation.setExpiresAt(now.plus(VALIDITY));
		invitationRepository.save(invitation);

		for (InvitationCode code : codes) {
			InvitationRecipient recipient = new InvitationRecipient();
			recipient.setInvitation(invitation);
			recipient.setFullName(code.fullName());
			recipient.setEmail(code.email());
			recipient.setCodeHash(code.codeHash());
			recipient.setCreatedAt(now);
			recipientRepository.save(recipient);
		}
		return new SavedInvitation(invitation.getId(), business.getName(), invitation.getExpiresAt());
	}

	/** Davet burada da kilitlenir; yoksa aynı anda sayılan yanlış deneme bu alanı eski, boş değeriyle ezerdi. */
	private void markAsSent(Long invitationId, List<InvitationCode> sentCodes) {
		List<String> codeHashes = new ArrayList<>();
		for (InvitationCode code : sentCodes) {
			codeHashes.add(code.codeHash());
		}
		transactions.executeWithoutResult(transaction -> {
			invitationRepository.lockById(invitationId);
			recipientRepository.markAsSent(invitationId, codeHashes, clock.instant());
		});
	}

	/** "Gitmedi" sayılan e-posta ulaşmış ve biri kodunu kullanmış olabilir; o zaman davet kalır. */
	private boolean deleteUnlessAccepted(Long invitationId) {
		Invitation invitation = invitationRepository.lockById(invitationId).orElseThrow();
		if (recipientRepository.countAccepted(invitationId) > 0) {
			return false;
		}
		recipientRepository.deleteAllOf(invitationId);
		invitationRepository.delete(invitation);
		return true;
	}

	// Davet edilen kişi

	@Override
	public StaffResponse resend(CurrentUser currentUser, Long recipientId) {
		Long businessId = businessAccessService.businessId(currentUser);
		String code = OneTimeCodes.generate();
		String codeHash = passwordEncoder.encode(code);
		RenewedCode renewed = transactions
				.execute(transaction -> renewCode(businessId, recipientId, code, codeHash));

		SavedInvitation invitation = renewed.invitation();
		List<InvitationCode> codes = List.of(renewed.code());
		if (invitationMails.send(invitation.businessName(), invitation.expiresAt(), codes).isEmpty()) {
			throw new BusinessRuleException(ErrorCode.EMAIL_NOT_SENT);
		}
		markAsSent(invitation.id(), codes);
		return transactions.execute(transaction -> toStaff(businessId));
	}

	private RenewedCode renewCode(Long businessId, Long recipientId, String code, String codeHash) {
		InvitationRecipient recipient = lockRecipient(businessId, recipientId);
		Invitation invitation = recipient.getInvitation();
		InvitationStatus invitationStatus = statusOf(invitation, recipientRepository.countAccepted(invitation.getId()));
		RecipientStatus status = statusOf(recipient, invitationStatus);
		if (status != RecipientStatus.WAITING && status != RecipientStatus.NOT_SENT
				&& status != RecipientStatus.LOCKED) {
			throw new ConflictException(ErrorCode.INVITATION_CHANGED);
		}

		recipient.setCodeHash(codeHash);
		recipient.setCodeSentAt(null);
		recipient.setAttemptCount(0);
		return new RenewedCode(
				new SavedInvitation(invitation.getId(), invitation.getBusiness().getName(), invitation.getExpiresAt()),
				new InvitationCode(recipient.getFullName(), recipient.getEmail(), code, codeHash));
	}

	@Override
	@Transactional
	public StaffResponse cancel(CurrentUser currentUser, Long recipientId) {
		Long businessId = businessAccessService.businessId(currentUser);
		InvitationRecipient recipient = lockRecipient(businessId, recipientId);
		if (recipient.getAcceptedAt() != null) {
			throw new ConflictException(ErrorCode.INVITATION_CHANGED);
		}
		if (recipient.getCancelledAt() == null) {
			recipient.setCancelledAt(clock.instant());
		}
		return toStaff(businessId);
	}

	/** Kişi, daveti kilitlendikten sonra okunur. */
	private InvitationRecipient lockRecipient(Long businessId, Long recipientId) {
		Long invitationId = recipientRepository.findInvitationId(recipientId, businessId).orElseThrow(this::notFound);
		invitationRepository.lockById(invitationId).orElseThrow(this::notFound);
		return recipientRepository.findById(recipientId).orElseThrow(this::notFound);
	}

	// Çalışan

	@Override
	@Transactional
	public StaffResponse remove(CurrentUser currentUser, Long employeeId) {
		Long businessId = businessAccessService.businessId(currentUser);
		Long userId = employeeRepository.findUserId(employeeId, businessId).orElseThrow(this::notFound);
		User user = userRepository.lockById(userId).orElseThrow(this::notFound);
		// Aynı anda gelen ikinci istek işin bittiğini görsün diye iş, kilitten sonra okunur
		Employee employee = employeeRepository.findById(employeeId).orElseThrow(this::notFound);
		if (employee.getEndedAt() == null) {
			employee.setEndedAt(clock.instant());
			if (user.isReturnsToPlayer()) {
				user.setRole(UserRole.PLAYER);
			} else {
				user.setStatus(UserStatus.PASSIVE);
			}
			sessionService.closeAll(userId);
		}
		return toStaff(businessId);
	}

	// Kadro

	private StaffResponse toStaff(Long businessId) {
		List<EmployeeResponse> employees = new ArrayList<>();
		for (Employee employee : employeeRepository.findCurrent(businessId)) {
			User user = employee.getUser();
			employees.add(new EmployeeResponse(employee.getId(), user.getFullName(), user.getEmail(),
					employee.getCreatedAt()));
		}

		List<Invitation> invitations = invitationRepository.findAllOf(businessId);
		Map<Long, List<InvitationRecipient>> recipients = new HashMap<>();
		for (Invitation invitation : invitations) {
			recipients.put(invitation.getId(), new ArrayList<>());
		}
		// Bütün davetlerin kişileri tek sorguda okunur
		for (InvitationRecipient recipient : recipientRepository.findAllOf(recipients.keySet())) {
			recipients.get(recipient.getInvitation().getId()).add(recipient);
		}

		List<InvitationResponse> invitationResponses = new ArrayList<>();
		for (Invitation invitation : invitations) {
			invitationResponses.add(toResponse(invitation, recipients.get(invitation.getId())));
		}
		return new StaffResponse(employees, invitationResponses);
	}

	private InvitationResponse toResponse(Invitation invitation, List<InvitationRecipient> recipients) {
		int acceptedCount = 0;
		for (InvitationRecipient recipient : recipients) {
			if (recipient.getAcceptedAt() != null) {
				acceptedCount++;
			}
		}
		InvitationStatus status = statusOf(invitation, acceptedCount);

		List<RecipientResponse> recipientResponses = new ArrayList<>();
		for (InvitationRecipient recipient : recipients) {
			recipientResponses.add(new RecipientResponse(recipient.getId(), recipient.getFullName(),
					recipient.getEmail(), statusOf(recipient, status)));
		}
		return new InvitationResponse(invitation.getId(), invitation.getWantedCount(), acceptedCount, status,
				invitation.getExpiresAt(), recipientResponses);
	}

	private InvitationStatus statusOf(Invitation invitation, int acceptedCount) {
		if (acceptedCount >= invitation.getWantedCount()) {
			return InvitationStatus.FULL;
		}
		return invitation.getExpiresAt().isAfter(clock.instant()) ? InvitationStatus.OPEN : InvitationStatus.EXPIRED;
	}

	/** Birden çok koşul sağlanıyorsa ilki geçerlidir. */
	private RecipientStatus statusOf(InvitationRecipient recipient, InvitationStatus invitationStatus) {
		if (recipient.getAcceptedAt() != null) {
			return RecipientStatus.ACCEPTED;
		}
		if (recipient.getCancelledAt() != null) {
			return RecipientStatus.CANCELLED;
		}
		if (invitationStatus == InvitationStatus.FULL) {
			return RecipientStatus.FULL;
		}
		if (invitationStatus == InvitationStatus.EXPIRED) {
			return RecipientStatus.EXPIRED;
		}
		if (recipient.getCodeSentAt() == null) {
			return RecipientStatus.NOT_SENT;
		}
		return recipient.getAttemptCount() >= IInvitationService.MAX_WRONG_ATTEMPTS ? RecipientStatus.LOCKED
				: RecipientStatus.WAITING;
	}

	private NotFoundException notFound() {
		return new NotFoundException(ErrorCode.NOT_FOUND);
	}

}
