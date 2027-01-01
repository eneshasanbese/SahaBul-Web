package com.sahabul.e2e.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.support.BrowserTestBase;
import com.sahabul.support.MutableClock;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/** Ekran 3: Parola sıfırlama. */
@Import(MutableClock.class)
class PasswordResetPageTest extends BrowserTestBase {

	private static final String CODE_SENT = "Bu e-postayla doğrulanmış bir hesap varsa kod gönderildi.";

	@Autowired
	private MutableClock clock;

	private User player;

	@BeforeEach
	void savePlayer() {
		clock.reset();
		player = testUsers.create(UserRole.PLAYER);
		givePassword(player);
	}

	@Test
	@DisplayName("Parolasını unutan kişi e-postadaki kodla yeni parola belirler ve onunla giriş yapar (FR-05)")
	void resetsPassword() {
		open("/login");
		click("open-password-reset");
		// Giriş sayfasında da aynı adlı e-posta alanı vardır; yeni sayfa beklenir
		find("reset-form");
		requestCode(player.getEmail());
		type("field-code", sentCode());
		click("submit");
		find("new-password-form");
		type("field-password", "yeniparola1");
		click("submit");

		waitForText("strip", "Parolan değişti. Yeni parolanla giriş yap.");
		waitForAddress("/login");
		type("field-email", player.getEmail());
		type("field-password", "yeniparola1");
		click("submit");
		waitForAddress("/pitches");
	}

	@Test
	@DisplayName("Kayıtlı olmayan e-postada da aynı yazı çıkar, kod gönderilmez (FR-05)")
	void hidesWhetherEmailIsRegistered() {
		open("/password-reset");
		requestCode("yok@example.com");

		waitForText("code-form", CODE_SENT);
		// Kod arka planda gönderilir; gelmediği kısa bir süre beklenerek görülür
		await().during(Duration.ofMillis(500)).until(() -> mail.countFor("yok@example.com") == 0);
	}

	@Test
	@DisplayName("Yanlış kodla yeni parola adımı açılmaz (FR-05)")
	void rejectsWrongCode() {
		open("/password-reset");
		requestCode(player.getEmail());
		String wrongCode = sentCode().equals("111111") ? "222222" : "111111";
		type("field-code", wrongCode);
		click("submit");

		waitForText("error-code", "Kod yanlış veya süresi dolmuş.");
		find("code-form");
	}

	@Test
	@DisplayName("Yeni parola yazılırken kodun süresi dolarsa kod adımına dönülür (FR-05)")
	void returnsToCodeStepWhenCodeExpires() {
		open("/password-reset");
		requestCode(player.getEmail());
		type("field-code", sentCode());
		click("submit");
		find("new-password-form");

		// Kod 10 dakika geçerlidir
		clock.advance(Duration.ofMinutes(11));
		type("field-password", "yeniparola1");
		click("submit");

		find("code-form");
		waitForText("error-code", "Kod yanlış veya süresi dolmuş.");
	}

	@Test
	@DisplayName("Yeni parola kurala uymuyorsa parola değişmez (FR-03)")
	void rejectsWeakPassword() {
		open("/password-reset");
		requestCode(player.getEmail());
		type("field-code", sentCode());
		click("submit");
		find("new-password-form");
		type("field-password", "kisa1");
		click("submit");

		waitForText("error-password", "Parola en az 8 karakter olmalı; bir harf ve bir rakam içermeli.");
		find("new-password-form");
	}

	@Test
	@DisplayName("Geri düğmesi e-posta adımını dolu alanla açar; yeni kod 60 saniye dolmadan istenemez (FR-05)")
	void goesBackToEmailStep() {
		open("/password-reset");
		requestCode(player.getEmail());
		assertThat(find("new-code").isEnabled()).isFalse();

		click("back");

		find("reset-form");
		assertThat(find("field-email").getDomProperty("value")).isEqualTo(player.getEmail());
	}

	private void requestCode(String email) {
		type("field-email", email);
		click("submit");
		find("code-form");
	}

	/** E-postadaki kod. Kod arka planda gönderildiği için e-posta beklenir. */
	private String sentCode() {
		await().until(() -> mail.countFor(player.getEmail()) == 1);
		return mail.lastCodeFor(player.getEmail());
	}

}
