package com.sahabul.e2e.agent.account;

import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.support.BrowserTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.WebElement;

/** Ekran 1: Giriş. */
class LoginLockPageTest extends BrowserTestBase {

	@Test
	@DisplayName("Art arda 5 yanlış parolada giriş kilitlenir ve doğru parolayla da girilemez (FR-07)")
	void locksOutAfterFiveWrongPasswords() {
		User player = testUsers.create(UserRole.PLAYER);
		givePassword(player);

		open("/login");
		type("field-email", player.getEmail());

		for (int i = 0; i < 5; i++) {
			WebElement passwordField = find("field-password");
			passwordField.clear();
			passwordField.sendKeys("yanlis123");
			click("submit");
			waitForText("error-password", i < 4 ? "E-posta veya parola yanlış." : "Çok fazla yanlış deneme yapıldı. 15 dakika sonra yeniden dene.");
		}

		WebElement passwordField = find("field-password");
		passwordField.clear();
		passwordField.sendKeys(PASSWORD);
		click("submit");
		waitForText("error-password", "Çok fazla yanlış deneme yapıldı. 15 dakika sonra yeniden dene.");
		waitForAddress("/login");
	}

}
