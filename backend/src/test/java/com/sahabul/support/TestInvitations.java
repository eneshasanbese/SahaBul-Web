package com.sahabul.support;

import com.sahabul.entity.Business;
import com.sahabul.entity.Invitation;
import com.sahabul.entity.InvitationRecipient;
import com.sahabul.repository.InvitationRecipientRepository;
import com.sahabul.repository.InvitationRepository;
import java.time.Clock;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Testlere, kodu bilinen çalışan davetleri hazırlar; e-posta göndermez. */
@TestComponent
@RequiredArgsConstructor
public class TestInvitations {

	private final InvitationRepository invitationRepository;

	private final InvitationRecipientRepository recipientRepository;

	private final PasswordEncoder passwordEncoder;

	private final Clock clock;

	/** Tek çalışan arayan davet ve onun tek kişisi kaydedilir. */
	public InvitationRecipient invite(Business business, String email, String code) {
		return addPerson(add(business, 1), email, code);
	}

	/** Kişisi olmayan, 7 gün geçerli davet kaydedilir. */
	public Invitation add(Business business, int wantedCount) {
		Invitation invitation = new Invitation();
		invitation.setBusiness(business);
		invitation.setWantedCount(wantedCount);
		invitation.setExpiresAt(clock.instant().plus(Duration.ofDays(7)));
		return invitationRepository.save(invitation);
	}

	/** Davete, kodu gönderilmiş "Davetli Kişi" eklenir. */
	public InvitationRecipient addPerson(Invitation invitation, String email, String code) {
		InvitationRecipient recipient = new InvitationRecipient();
		recipient.setInvitation(invitation);
		recipient.setFullName("Davetli Kişi");
		recipient.setEmail(email);
		recipient.setCodeHash(passwordEncoder.encode(code));
		recipient.setCodeSentAt(clock.instant());
		return recipientRepository.save(recipient);
	}

}
