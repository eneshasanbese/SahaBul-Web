package com.sahabul.e2e.account;

import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.support.BrowserTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Ekran 1: Giriş. */
class LoginPageTest extends BrowserTestBase {

	@Test
	@DisplayName("Yanlış parolayla giriş yapılamaz (FR-04)")
	void rejectsWrongPassword() {
		User player = testUsers.create(UserRole.PLAYER);
		givePassword(player);

		open("/login");
		type("field-email", player.getEmail());
		type("field-password", "yanlis123");
		click("submit");

		waitForText("error-password", "E-posta veya parola yanlış.");
		waitForAddress("/login");
	}

	@Test
	@DisplayName("Çıkış yapınca oturum kapanır; kişisel sayfa yeniden giriş ister (FR-04)")
	void logsOut() {
		loginAs(testUsers.create(UserRole.PLAYER));
		open("/bookings");
		find("tab-upcoming");

		click("logout");
		waitForAddress("/login");

		open("/bookings");
		waitForAddress("/login");
	}

}
