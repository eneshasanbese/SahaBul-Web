package com.sahabul.e2e.account;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.support.BrowserTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Ekran 2: Kayıt. */
class SignUpPageTest extends BrowserTestBase {

	private static final String EMAIL = "yeni@example.com";

	@Test
	@DisplayName("Oyuncu e-postadaki kodla kaydolur, çıkış yapar ve aynı parolayla yeniden girer (FR-01, FR-02, FR-04)")
	void signsUpAndLogsInAgain() {
		open("/register");
		fillForm(PASSWORD);
		click("submit");
		find("verify-form");
		type("field-code", mail.lastCodeFor(EMAIL));
		click("submit");
		waitForAddress("/pitches");
		waitForText("user-name", "Örnek Kişi");

		click("logout");
		waitForAddress("/login");
		type("field-email", EMAIL);
		type("field-password", PASSWORD);
		click("submit");
		waitForAddress("/pitches");
	}

	@Test
	@DisplayName("İşletme sahibi olarak kaydolan kişiye başvuru sayfası açılır (FR-01)")
	void signsUpAsOwner() {
		open("/register");
		click("role-OWNER");
		fillForm(PASSWORD);
		click("submit");
		find("verify-form");
		type("field-code", mail.lastCodeFor(EMAIL));
		click("submit");

		waitForAddress("/business");
	}

	@Test
	@DisplayName("Yanlış kod hesabı açmaz (FR-02)")
	void rejectsWrongCode() {
		open("/register");
		fillForm(PASSWORD);
		click("submit");
		find("verify-form");
		String wrongCode = mail.lastCodeFor(EMAIL).equals("111111") ? "222222" : "111111";
		type("field-code", wrongCode);
		click("submit");

		waitForText("error-code", "Kod yanlış veya süresi dolmuş.");
		waitForAddress("/register");
	}

	@Test
	@DisplayName("Kısa parola yazılırsa kod gönderilmez, hata alanın altında görünür (FR-01)")
	void rejectsShortPassword() {
		open("/register");
		fillForm("kisa1");
		click("submit");

		assertThat(find("error-password").getText()).isNotBlank();
		assertThat(mail.countFor(EMAIL)).isZero();
	}

	private void fillForm(String password) {
		type("field-fullName", "Örnek Kişi");
		type("field-email", EMAIL);
		type("field-phone", "5000000001");
		type("field-password", password);
	}

}
