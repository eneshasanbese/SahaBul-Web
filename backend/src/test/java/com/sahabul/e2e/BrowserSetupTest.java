package com.sahabul.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Business;
import com.sahabul.entity.User;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.support.BrowserTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Selenium altyapısını sınar: tarayıcı, web sayfaları, backend, veritabanı ve sahte e-posta birlikte çalışıyor mu? */
class BrowserSetupTest extends BrowserTestBase {

	@Test
	@DisplayName("Site açılınca giriş sayfası gelir")
	void opensSite() {
		open("/");

		waitForAddress("/login");
		assertThat(find("login-form").getText()).contains("Giriş yap");
	}

	@Test
	@DisplayName("Testin hazırladığı kullanıcı, parolasıyla formdan giriş yapar")
	void logsInWithPassword() {
		User player = testUsers.create(UserRole.PLAYER);
		givePassword(player);

		open("/login");
		type("field-email", player.getEmail());
		type("field-password", PASSWORD);
		click("submit");

		waitForAddress("/pitches");
		assertThat(find("user-name").getText()).isEqualTo(player.getFullName());
	}

	@Test
	@DisplayName("Veritabanına yazılan başvuru, girişi hazır yöneticinin sayfasında görünür")
	void showsPreparedData() {
		Business business = testBusinesses.create(BusinessStatus.PENDING);
		loginAs(testUsers.create(UserRole.ADMIN));

		open("/businesses");

		assertThat(find("business-" + business.getId()).getText()).contains("Örnek Halı Saha");
	}

	@Test
	@DisplayName("Kayıtta gönderilen kod gerçek adrese gitmez, testte okunur")
	void readsCodeFromFakeMail() {
		open("/register");
		type("field-fullName", "Örnek Oyuncu");
		type("field-email", "oyuncu@example.com");
		type("field-phone", "5000000001");
		type("field-password", PASSWORD);
		click("submit");

		find("verify-form");
		assertThat(mail.lastCodeFor("oyuncu@example.com")).hasSize(6);
	}

}
