package com.sahabul.e2e.account;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.User;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.support.BrowserTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;

/** Ekran 5: Hesabım. */
class AccountPageTest extends BrowserTestBase {

	@Test
	@DisplayName("Oyuncu kendi bilgilerini görür; işletme satırları onda yoktur")
	void showsPlayerAccount() {
		User player = testUsers.create(UserRole.PLAYER);
		loginAs(player);

		open("/account");

		waitForText("full-name", player.getFullName());
		waitForText("role", "Oyuncu");
		waitForText("info-email", player.getEmail());
		assertThat(find("info-phone").getText()).startsWith("+90 500");
		find("open-invitation");
		assertHidden("open-business");
		assertHidden("open-employees");
	}

	@Test
	@DisplayName("Onaylı sahip İşletmem'i Hesabım'dan açar")
	void opensBusinessOfApprovedOwner() {
		loginAs(testBusinesses.create().getOwner());

		open("/account");
		waitForText("role", "İşletme sahibi");
		find("open-employees");
		assertHidden("open-invitation");
		click("open-business");

		waitForAddress("/account/business");
	}

	@Test
	@DisplayName("Başvurusu bekleyen sahipte işletme satırları yoktur")
	void hidesBusinessRowsFromPendingOwner() {
		loginAs(testBusinesses.create(BusinessStatus.PENDING).getOwner());

		open("/account");

		waitForText("role", "İşletme sahibi");
		assertHidden("open-business");
		assertHidden("open-employees");
	}

	@Test
	@DisplayName("Yönetici yalnız parolasını ve temayı değiştirir; adı değişmez, telefonu yoktur (FR-08)")
	void limitsAdminAccount() {
		loginAs(testUsers.create(UserRole.ADMIN));

		open("/account");

		waitForText("role", "Yönetici");
		find("change-password");
		find("change-theme");
		assertHidden("info-phone");
		assertHidden("change-name");
		assertHidden("change-phone");
	}

	@Test
	@DisplayName("Ad değişince sayfada ve üst menüde yeni ad görünür, yenileyince de kalır (FR-08)")
	void changesName() {
		loginAs(testUsers.create(UserRole.PLAYER));
		open("/account");

		click("change-name");
		replace("field-fullName", "Yeni Ad");
		click("submit");

		waitUntilGone("account-dialog");
		waitForText("full-name", "Yeni Ad");
		waitForText("user-name", "Yeni Ad");
		open("/account");
		waitForText("full-name", "Yeni Ad");
	}

	@Test
	@DisplayName("Ad boş bırakılamaz (FR-08)")
	void rejectsEmptyName() {
		User player = testUsers.create(UserRole.PLAYER);
		loginAs(player);
		open("/account");

		click("change-name");
		replace("field-fullName", " ");
		click("submit");

		waitForText("error-fullName", "Adını yaz.");
		waitForText("full-name", player.getFullName());
	}

	@Test
	@DisplayName("Telefon değişince sayfada yeni numara görünür (FR-08)")
	void changesPhone() {
		loginAs(testUsers.create(UserRole.PLAYER));
		open("/account");

		click("change-phone");
		replace("field-phone", "5551112233");
		click("submit");

		waitUntilGone("account-dialog");
		waitForText("info-phone", "+90 555 111 22 33");
	}

	@Test
	@DisplayName("Başka hesabın telefonu yazılamaz; hata pencerede görünür (FR-08)")
	void rejectsTakenPhone() {
		User other = testUsers.create(UserRole.PLAYER);
		loginAs(testUsers.create(UserRole.PLAYER));
		open("/account");

		click("change-phone");
		replace("field-phone", other.getPhone().replace("+90", ""));
		click("submit");

		assertThat(find("error-phone").getText()).isNotBlank();
		find("account-dialog");
	}

	@Test
	@DisplayName("Parolasını değiştiren kişi yeni parolasıyla giriş yapar (FR-08)")
	void changesPassword() {
		User player = testUsers.create(UserRole.PLAYER);
		givePassword(player);
		loginAs(player);
		open("/account");

		click("change-password");
		type("field-currentPassword", PASSWORD);
		type("field-newPassword", "yeniparola1");
		click("submit");
		waitUntilGone("account-dialog");

		click("logout");
		waitForAddress("/login");
		type("field-email", player.getEmail());
		type("field-password", "yeniparola1");
		click("submit");
		waitForAddress("/pitches");
	}

	@Test
	@DisplayName("Mevcut parola yanlışsa parola değişmez (FR-08)")
	void rejectsWrongCurrentPassword() {
		User player = testUsers.create(UserRole.PLAYER);
		givePassword(player);
		loginAs(player);
		open("/account");

		click("change-password");
		type("field-currentPassword", "yanlis123");
		type("field-newPassword", "yeniparola1");
		click("submit");

		waitForText("error-currentPassword", "Mevcut parola yanlış.");
		find("account-dialog");
	}

	@Test
	@DisplayName("Yeni parola kurala uymuyorsa hata alanın altında görünür (FR-03)")
	void rejectsWeakNewPassword() {
		loginAs(testUsers.create(UserRole.PLAYER));
		open("/account");

		click("change-password");
		type("field-currentPassword", PASSWORD);
		type("field-newPassword", "kisa1");
		click("submit");

		waitForText("error-newPassword", "Parola en az 8 karakter olmalı; bir harf ve bir rakam içermeli.");
	}

	@Test
	@DisplayName("Seçilen tema hemen uygulanır; yenileyince ve çıkış yapınca da kalır (FR-74)")
	void keepsSelectedTheme() {
		loginAs(testUsers.create(UserRole.PLAYER));
		open("/account");
		waitForText("change-theme", "Cihaz ayarına uy");

		// Cihazın kendi teması bilinmediği için iki tema da denenir
		selectTheme("theme-light", "Açık");
		String lightBackground = backgroundColor();
		open("/account");
		waitForText("change-theme", "Açık");
		assertThat(backgroundColor()).isEqualTo(lightBackground);

		selectTheme("theme-dark", "Karanlık");
		String darkBackground = backgroundColor();
		assertThat(darkBackground).isNotEqualTo(lightBackground);
		open("/account");
		waitForText("change-theme", "Karanlık");
		assertThat(backgroundColor()).isEqualTo(darkBackground);

		click("logout");
		find("login-form");
		assertThat(backgroundColor()).isEqualTo(darkBackground);
	}

	private void selectTheme(String option, String text) {
		click("change-theme");
		click(option);
		waitUntilGone("theme-dialog");
		waitForText("change-theme", text);
	}

	/** Alanda yazanı silip yerine yenisini yazar. */
	private void replace(String testId, String text) {
		WebElement field = find(testId);
		driver.executeScript("arguments[0].select()", field);
		field.sendKeys(text);
	}

	private String backgroundColor() {
		return driver.findElement(By.tagName("body")).getCssValue("background-color");
	}

	private void assertHidden(String testId) {
		assertThat(driver.findElements(By.cssSelector("[data-testid='" + testId + "']"))).isEmpty();
	}

}
