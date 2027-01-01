package com.sahabul.e2e.staff;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.springframework.beans.factory.annotation.Autowired;

import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Invitation;
import com.sahabul.entity.InvitationRecipient;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.enums.UserStatus;
import com.sahabul.repository.BookingRepository;
import com.sahabul.repository.InvitationRecipientRepository;
import com.sahabul.repository.UserRepository;
import com.sahabul.support.BrowserTestBase;
import com.sahabul.util.TurkeyTime;

/** Ekran 4: davet edilen kişinin kodla çalışan olması. */
class InvitationPageTest extends BrowserTestBase {

	private static final String EMAIL = "davetli@example.com";

	private static final String CODE = "123456";

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private BookingRepository bookingRepository;

	@Autowired
	private InvitationRecipientRepository recipientRepository;

	private Business business;

	@BeforeEach
	void saveBusiness() {
		business = testBusinesses.create();
	}

	// Girişsiz kişi

	@Test
	@DisplayName("Hesabı olmayan kişi kodu, telefonunu ve parolasını yazıp çalışan olur; takvim açılır (FR-67)")
	void joinsWithoutAccount() {
		testInvitations.invite(business, EMAIL, CODE);
		open("/login");
		click("open-invitation");
		enterCode(EMAIL, CODE);
		find("join-form");
		type("field-phone", "5550000001");
		type("field-password", PASSWORD);
		click("submit");

		waitForAddress("/calendar");
		assertThat(roleOf(EMAIL)).isEqualTo(UserRole.EMPLOYEE);
	}

	@Test
	@DisplayName("İşten ayrılmış kişi yalnız yeni parola belirler; telefonu sorulmaz (FR-67)")
	void joinsWithPassiveAccount() {
		User user = testUsers.create(UserRole.EMPLOYEE);
		user.setStatus(UserStatus.PASSIVE);
		userRepository.save(user);
		testInvitations.invite(business, user.getEmail(), CODE);
		open("/invitation");
		enterCode(user.getEmail(), CODE);
		waitForText("join-form", "Şimdi yeni parolanı yaz.");
		assertHidden("field-phone");
		type("field-password", PASSWORD);
		click("submit");

		waitForAddress("/calendar");
	}

	@Test
	@DisplayName("Yanlış kodla ikinci adım açılmaz (FR-67)")
	void rejectsWrongCode() {
		testInvitations.invite(business, EMAIL, CODE);
		open("/invitation");

		enterCode(EMAIL, "654321");

		waitForText("error-code", "Kod yanlış veya süresi dolmuş.");
		find("invitation-form");
	}

	@Test
	@DisplayName("Bilgiler yazılırken davet iptal edilirse kod adımına dönülür (FR-67)")
	void returnsToCodeWhenInvitationIsCancelled() {
		InvitationRecipient person = testInvitations.invite(business, EMAIL, CODE);
		open("/invitation");
		enterCode(EMAIL, CODE);
		find("join-form");
		person.setCancelledAt(Instant.now());
		recipientRepository.save(person);
		type("field-phone", "5550000001");
		type("field-password", PASSWORD);
		click("submit");

		find("invitation-form");
		waitForText("error-code", "Kod yanlış veya süresi dolmuş.");
	}

	@Test
	@DisplayName("Başka hesaptaki telefonla ve zayıf parolayla çalışan olunamaz (FR-01, FR-03)")
	void checksPhoneAndPassword() {
		User other = testUsers.create(UserRole.PLAYER);
		testInvitations.invite(business, EMAIL, CODE);
		open("/invitation");
		enterCode(EMAIL, CODE);
		find("join-form");
		type("field-phone", other.getPhone().substring("+90".length()));
		type("field-password", "kısa");
		click("submit");
		waitForText("error-password", "Parola en az 8 karakter olmalı");

		type("field-password", "parola12");
		click("submit");

		waitForText("error-phone", "Bu telefon numarası başka bir hesapta kayıtlı.");
	}

	@Test
	@DisplayName("Kabulün cevabı gelmezse yeniden deneyince hesap açılmış olarak takvim gelir (FR-67)")
	void continuesWhenAnswerIsLost() {
		testInvitations.invite(business, EMAIL, CODE);
		open("/invitation");
		enterCode(EMAIL, CODE);
		find("join-form");
		type("field-phone", "5550000001");
		type("field-password", PASSWORD);
		// Sıradaki istek backend'e ulaşır ama sayfa cevabını alamaz
		driver.executeScript("""
				const send = window.fetch
				window.fetch = async (path, options) => {
					window.fetch = send
					await send(path, options)
					throw new TypeError('Cevap gelmedi')
				}""");
		click("submit");
		waitForText("strip", "Bağlantı kurulamadı.");

		click("strip-retry");

		waitForAddress("/calendar");
	}

	@Test
	@DisplayName("Aranan sayı dolduysa kod doğru olsa da kişi çalışan olamaz (FR-66)")
	void showsFullInvitation() {
		Invitation invitation = testInvitations.add(business, 1);
		InvitationRecipient first = testInvitations.addPerson(invitation, "ilk@example.com", "111111");
		first.setAcceptedAt(Instant.now());
		recipientRepository.save(first);
		testInvitations.addPerson(invitation, EMAIL, CODE);
		open("/login");
		click("open-invitation");

		enterCode(EMAIL, CODE);

		waitForText("result", "Kontenjan doldu");
		click("close-result");
		waitForAddress("/login");
	}

	@Test
	@DisplayName("İşletme hesabı olan kişi çalışan olamaz (FR-67)")
	void rejectsOwner() {
		User owner = testBusinesses.create().getOwner();
		testInvitations.invite(business, owner.getEmail(), CODE);
		open("/invitation");

		enterCode(owner.getEmail(), CODE);

		waitForText("result", "İşletme hesabı çalışan olamaz.");
	}

	// Oyuncu hesabı olan kişi

	@Test
	@DisplayName("Oyuncu hesabı olan kişi giriş yapar, kodu yeniden yazmadan çalışan olur ve yeniden giriş yapar (FR-67)")
	void joinsAfterLogin() {
		User player = savePlayer();
		testInvitations.invite(business, player.getEmail(), CODE);
		open("/invitation");
		enterCode(player.getEmail(), CODE);
		waitForText("result", "Önce giriş yap");
		click("go-login");
		waitForAddress("/login");
		assertThat(find("field-email").getDomProperty("value")).isEqualTo(player.getEmail());
		type("field-password", PASSWORD);
		click("submit");

		find("player-invitation-form");
		assertThat(find("field-code").getDomProperty("value")).isEqualTo(CODE);
		click("submit");

		waitForAddress("/login");
		waitForText("strip", "Oturumun kapandı. Yeniden giriş yap.");
		assertThat(roleOf(player.getEmail())).isEqualTo(UserRole.EMPLOYEE);
		type("field-email", player.getEmail());
		type("field-password", PASSWORD);
		click("submit");
		waitForAddress("/calendar");
	}

	@Test
	@DisplayName("Davet için başka bir hesapla giriş yapılırsa o kişinin ilk sayfası açılır (FR-67)")
	void forgetsInvitationOfOtherAccount() {
		User invited = savePlayer();
		User other = savePlayer();
		testInvitations.invite(business, invited.getEmail(), CODE);
		open("/invitation");
		enterCode(invited.getEmail(), CODE);
		click("go-login");
		waitForAddress("/login");
		find("field-email").clear();
		type("field-email", other.getEmail());
		type("field-password", PASSWORD);
		click("submit");

		waitForAddress("/pitches");
		// Davet edilenin e-postası bu bilgisayarda kalmaz
		click("logout");
		waitForAddress("/login");
		assertThat(find("field-email").getDomProperty("value")).isEmpty();
	}

	@Test
	@DisplayName("Giriş yapmış oyuncu daveti Hesabım'dan yalnız kodla kabul eder (FR-67)")
	void joinsFromAccount() {
		User player = savePlayer();
		testInvitations.invite(business, player.getEmail(), CODE);
		loginAs(player);
		open("/account");
		click("open-invitation");
		find("player-invitation-form");
		type("field-code", CODE);
		click("submit");

		waitForAddress("/login");
		assertThat(roleOf(player.getEmail())).isEqualTo(UserRole.EMPLOYEE);
	}

	@Test
	@DisplayName("Gelecek rezervasyonu olan oyuncu neyin bitmesi gerektiğini görür ve oyuncu kalır (FR-67)")
	void showsBlockers() {
		User player = savePlayer();
		Booking booking = testBusinesses.addBooking(testBusinesses.addPublishedPitch(business),
				TurkeyTime.at(LocalDate.now(TurkeyTime.ZONE).plusDays(3), 20));
		booking.setPlayer(player);
		bookingRepository.save(booking);
		testInvitations.invite(business, player.getEmail(), CODE);
		loginAs(player);
		open("/account");
		click("open-invitation");
		find("player-invitation-form");
		type("field-code", CODE);
		click("submit");

		waitForText("blockers", "Daveti henüz kabul edemezsin.");
		waitForText("blocker-0", "Gelecek rezervasyon");
		waitForText("blocker-0", "Örnek Halı Saha · A Sahası · ");
		waitForText("blocker-0", "20:00");
		click("close-result");
		waitForAddress("/account");
		assertThat(roleOf(player.getEmail())).isEqualTo(UserRole.PLAYER);
	}

	private void enterCode(String email, String code) {
		find("invitation-form");
		type("field-email", email);
		type("field-code", code);
		click("submit");
	}

	private void assertHidden(String testId) {
		assertThat(driver.findElements(By.cssSelector("[data-testid='" + testId + "']"))).isEmpty();
	}

	/** Formdan giriş yapabilen oyuncu. */
	private User savePlayer() {
		User player = testUsers.create(UserRole.PLAYER);
		givePassword(player);
		return player;
	}

	private UserRole roleOf(String email) {
		for (User user : userRepository.findAll()) {
			if (user.getEmail().equals(email)) {
				return user.getRole();
			}
		}
		throw new AssertionError("Hesap yok: " + email);
	}

}
