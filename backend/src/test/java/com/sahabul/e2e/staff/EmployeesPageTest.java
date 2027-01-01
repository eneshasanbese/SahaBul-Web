package com.sahabul.e2e.staff;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.sahabul.entity.Business;
import com.sahabul.entity.Employee;
import com.sahabul.entity.Invitation;
import com.sahabul.entity.InvitationRecipient;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.InvitationRecipientRepository;
import com.sahabul.repository.InvitationRepository;
import com.sahabul.support.BrowserTestBase;

/** Ekran 20: sahibin çalışanları görmesi, davet etmesi ve çıkarması. */
class EmployeesPageTest extends BrowserTestBase {

	private static final String FIRST = "ilk@example.com";

	private static final String SECOND = "ikinci@example.com";

	@Autowired
	private InvitationRepository invitationRepository;

	@Autowired
	private InvitationRecipientRepository recipientRepository;

	private Business business;

	@BeforeEach
	void loginAsOwner() {
		business = testBusinesses.create();
		loginAs(business.getOwner());
	}

	@Test
	@DisplayName("Çalışanı ve daveti olmayan sahip boş sayfayı görür ve davet edebilir (FR-13)")
	void showsEmptyPage() {
		open("/account");
		click("open-employees");

		waitForText("empty", "Henüz çalışanın yok");
		find("invite");
	}

	@Test
	@DisplayName("Çalışanlar adı, e-postası ve işe başladığı günle listelenir (FR-14)")
	void listsEmployees() {
		User user = testUsers.create(UserRole.EMPLOYEE);
		Employee employee = testBusinesses.hire(business, user);

		open("/account/employees");

		waitForText("employees-title", "Çalışanlar (1)");
		String row = find("employee-" + employee.getId()).getText();
		assertThat(row).contains(user.getFullName(), user.getEmail(), "beri");
	}

	@Test
	@DisplayName("Sahip iki kişiyi davet eder; ikisine de kod gider ve davet listede görünür (FR-13)")
	void invitesPeople() {
		openInviteDialog();
		type("field-wantedCount", "1");
		writePerson(0, "Selin Ak", FIRST);
		click("add-person");
		writePerson(1, "Can Su", SECOND);
		click("send-invitation");

		waitUntilGone("invite-dialog");
		Invitation invitation = onlyInvitation();
		waitForText("invitation-" + invitation.getId(), "1 çalışan aranıyor");
		waitForText("invitation-" + invitation.getId(), "Kimse kabul etmedi");
		waitForText("invitation-status-" + invitation.getId(), "Açık");
		waitForText("recipient-status-" + recipient(FIRST).getId(), "Bekliyor");
		waitForText("recipient-status-" + recipient(SECOND).getId(), "Bekliyor");
		waitForText("no-employees", "Henüz kabul eden yok.");
		assertThat(mail.countFor(FIRST)).isEqualTo(1);
		assertThat(mail.countFor(SECOND)).isEqualTo(1);
	}

	@Test
	@DisplayName("Boş davet gönderilmez; eksik alanların altında ne yazılacağı görünür (FR-13)")
	void rejectsEmptyForm() {
		openInviteDialog();

		click("send-invitation");

		waitForText("error-wantedCount", "Kaç çalışan aradığını yaz.");
		waitForText("error-people[0].fullName", "Adını yaz.");
		waitForText("error-people[0].email", "Geçerli bir e-posta yaz.");
		assertThat(invitationRepository.count()).isZero();
	}

	@Test
	@DisplayName("Aranan sayı davet edilen kişi sayısını geçemez; kişi eklenince hata kalkar (FR-13)")
	void limitsWantedCount() {
		openInviteDialog();
		type("field-wantedCount", "2");
		writePerson(0, "Selin Ak", FIRST);
		click("send-invitation");
		waitForText("error-wantedCount", "Aradığın sayı, davet ettiğin kişi sayısından fazla olamaz.");

		click("add-person");

		waitUntilGone("error-wantedCount");
	}

	@Test
	@DisplayName("Aynı e-posta iki kişiye yazılamaz; fazla kişi silinince davet gider (FR-13)")
	void rejectsRepeatedEmail() {
		openInviteDialog();
		type("field-wantedCount", "1");
		writePerson(0, "Selin Ak", FIRST);
		click("add-person");
		writePerson(1, "Can Su", "ILK@example.com");
		click("send-invitation");
		waitForText("error-people[1].email", "Bu e-posta listede iki kez var.");

		click("remove-person-1");
		click("send-invitation");

		waitUntilGone("invite-dialog");
		assertThat(mail.countFor(FIRST)).isEqualTo(1);
	}

	@Test
	@DisplayName("Zaten çalışan kişi davet edilemez (FR-13)")
	void rejectsCurrentEmployee() {
		User employee = testBusinesses.hire(business);
		openInviteDialog();
		type("field-wantedCount", "1");
		writePerson(0, employee.getFullName(), employee.getEmail());

		click("send-invitation");

		waitForText("error-people[0].email", "Bu kişi zaten çalışanın.");
	}

	@Test
	@DisplayName("Bir kişiye kod gidemezse davet yine açılır ve kime gitmediği yazar (FR-13)")
	void showsUndeliveredCode() {
		mail.failFor(SECOND);
		openInviteDialog();
		type("field-wantedCount", "1");
		writePerson(0, "Selin Ak", FIRST);
		click("add-person");
		writePerson(1, "Can Su", SECOND);
		click("send-invitation");

		waitForText("strip", "1 kişiye kod gönderilemedi.");
		waitForText("recipient-status-" + recipient(FIRST).getId(), "Bekliyor");
		waitForText("recipient-status-" + recipient(SECOND).getId(), "Kod gitmedi");
	}

	@Test
	@DisplayName("Kimseye kod gidemezse pencere dolu kalır ve yeniden denenebilir (FR-13)")
	void keepsFormWhenNothingIsSent() {
		mail.setFailing(true);
		openInviteDialog();
		type("field-wantedCount", "1");
		writePerson(0, "Selin Ak", FIRST);
		click("send-invitation");
		waitForText("dialog-error", "Davet gönderilemedi. Yeniden dene.");

		mail.setFailing(false);
		click("send-invitation");

		waitUntilGone("invite-dialog");
		assertThat(mail.countFor(FIRST)).isEqualTo(1);
	}

	@Test
	@DisplayName("Davet kaydedilip cevabı gelmezse yeniden deneyince ikinci davet açılmaz (FR-13)")
	void doesNotInviteTwiceWhenAnswerIsLost() {
		openInviteDialog();
		type("field-wantedCount", "1");
		writePerson(0, "Selin Ak", FIRST);
		loseNextAnswer();
		click("send-invitation");
		waitForText("dialog-error", "Bağlantı kurulamadı. Yeniden dene.");

		click("send-invitation");

		waitUntilGone("invite-dialog");
		find("invitation-" + onlyInvitation().getId());
		assertThat(mail.countFor(FIRST)).isEqualTo(1);
	}

	@Test
	@DisplayName("Kişiye yeni kod gönderilir (FR-13)")
	void resendsCode() {
		InvitationRecipient person = testInvitations.invite(business, FIRST, "111111");
		open("/account/employees");
		click("recipient-" + person.getId());
		waitForText("recipient-note", FIRST + " · Bekliyor · ");
		click("resend");

		waitForText("strip", "Yeni kod gönderildi.");
		waitUntilGone("recipient-dialog");
		assertThat(mail.countFor(FIRST)).isEqualTo(1);
	}

	@Test
	@DisplayName("Yeni kod gidemezse bu yazar; \"Yeniden dene\" kodu gönderir (FR-13)")
	void retriesResend() {
		InvitationRecipient person = testInvitations.invite(business, FIRST, "111111");
		mail.setFailing(true);
		open("/account/employees");
		click("recipient-" + person.getId());
		click("resend");
		waitForText("strip", "Kod gönderilemedi.");
		waitForText("recipient-status-" + person.getId(), "Kod gitmedi");

		mail.setFailing(false);
		click("strip-retry");

		waitForText("strip", "Yeni kod gönderildi.");
		waitForText("recipient-status-" + person.getId(), "Bekliyor");
	}

	@Test
	@DisplayName("Sahip bir kişinin davetini iptal eder; kişi listede \"İptal ettin\" diye kalır (FR-13)")
	void cancelsInvitation() {
		InvitationRecipient person = testInvitations.invite(business, FIRST, "111111");
		open("/account/employees");
		click("recipient-" + person.getId());
		click("cancel-invitation");
		waitForText("confirm-dialog", "Davetli Kişi'nin daveti iptal edilsin mi?");
		click("confirm");

		waitForText("recipient-status-" + person.getId(), "İptal ettin");
		waitUntilGone("confirm-dialog");
		assertThat(recipient(FIRST).getCancelledAt()).isNotNull();
	}

	@Test
	@DisplayName("Kişi bu arada daveti kabul ettiyse iptal edilemez ve liste yenilenir (FR-13)")
	void showsChangedInvitation() {
		InvitationRecipient person = testInvitations.invite(business, FIRST, "111111");
		open("/account/employees");
		click("recipient-" + person.getId());
		click("cancel-invitation");
		person.setAcceptedAt(Instant.now());
		recipientRepository.save(person);
		click("confirm");

		waitForText("strip", "Davetin durumu değişti.");
		waitForText("recipient-status-" + person.getId(), "Kabul etti");
		assertThat(recipient(FIRST).getCancelledAt()).isNull();
	}

	@Test
	@DisplayName("Aranan sayı dolunca davet \"Doldu\", kalan kişiler \"Geçersiz\" görünür (FR-66)")
	void showsFullInvitation() {
		Invitation invitation = testInvitations.add(business, 1);
		InvitationRecipient accepted = testInvitations.addPerson(invitation, FIRST, "111111");
		accepted.setAcceptedAt(Instant.now());
		recipientRepository.save(accepted);
		InvitationRecipient late = testInvitations.addPerson(invitation, SECOND, "222222");

		open("/account/employees");

		waitForText("invitation-status-" + invitation.getId(), "Doldu");
		waitForText("invitation-" + invitation.getId(), "1 kişi kabul etti");
		waitForText("recipient-status-" + late.getId(), "Geçersiz");
		// Yapılacak işlem kalmadığı için satır düğme değildir
		assertThat(find("recipient-" + late.getId()).getTagName()).isEqualTo("div");
	}

	@Test
	@DisplayName("Sahip çalışanı çıkarır; çalışan listeden kalkar ve oturumu kapanır (FR-14)")
	void removesEmployee() {
		User user = testUsers.create(UserRole.EMPLOYEE);
		Employee employee = testBusinesses.hire(business, user);
		open("/account/employees");
		click("remove-" + employee.getId());
		waitForText("confirm-dialog", user.getFullName() + " çıkarılsın mı?");
		click("confirm");

		waitUntilGone("employee-" + employee.getId());
		waitForText("no-employees", "Henüz kabul eden yok.");
		// Çıkarılan kişi takvimi artık açamaz
		loginAs(user);
		open("/calendar");
		waitForAddress("/login");
	}

	private void openInviteDialog() {
		open("/account/employees");
		click("invite");
		find("invite-dialog");
	}

	private void writePerson(int index, String fullName, String email) {
		type("field-people[" + index + "].fullName", fullName);
		type("field-people[" + index + "].email", email);
	}

	/** Sıradaki istek backend'e ulaşır ama sayfa cevabını alamaz. */
	private void loseNextAnswer() {
		driver.executeScript("""
				const send = window.fetch
				window.fetch = async (path, options) => {
					window.fetch = send
					await send(path, options)
					throw new TypeError('Cevap gelmedi')
				}""");
	}

	private Invitation onlyInvitation() {
		assertThat(invitationRepository.findAll()).hasSize(1);
		return invitationRepository.findAll().getFirst();
	}

	private InvitationRecipient recipient(String email) {
		for (InvitationRecipient person : recipientRepository.findAll()) {
			if (person.getEmail().equals(email)) {
				return person;
			}
		}
		throw new AssertionError("Davet edilmedi: " + email);
	}

}
