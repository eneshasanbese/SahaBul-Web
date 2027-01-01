package com.sahabul.e2e.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.sahabul.entity.User;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.enums.UserStatus;
import com.sahabul.repository.UserRepository;
import com.sahabul.support.BrowserTestBase;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.springframework.beans.factory.annotation.Autowired;

/** Ekran 23: yöneticinin kullanıcıları listelemesi, araması, askıya alması ve yeniden açması. */
class UsersPageTest extends BrowserTestBase {

	@Autowired
	private UserRepository userRepository;

	private User admin;

	@BeforeEach
	void saveAdmin() {
		admin = testUsers.create(UserRole.ADMIN);
	}

	@Test
	@DisplayName("Kullanıcılar Türk alfabesine göre rolleriyle listelenir; yönetici listede yoktur (FR-61)")
	void listsUsers() {
		User third = save("Deniz Örnek", UserRole.PLAYER);
		User second = save("Çağla Örnek", UserRole.EMPLOYEE);
		User first = save("Can Örnek", UserRole.OWNER);
		openUsers();

		String list = find("list").getText();
		assertThat(list).containsSubsequence("Can Örnek", "Çağla Örnek", "Deniz Örnek");
		assertThat(list).doesNotContain(admin.getFullName());
		waitForText("role-" + first.getId(), "İşletme sahibi");
		waitForText("role-" + second.getId(), "Çalışan");
		waitForText("role-" + third.getId(), "Oyuncu");
		assertHidden("status-" + first.getId());
	}

	@Test
	@DisplayName("Kullanıcı adıyla ve e-postasıyla bulunur; arama yenileyince kaybolmaz (FR-61)")
	void searchesUsers() {
		User ayse = save("Ayşe Örnek", UserRole.PLAYER);
		User mehmet = save("Mehmet Deneme", UserRole.PLAYER);
		openUsers();

		type("search", "ayşe");
		waitForText("result-count", "1 kullanıcı bulundu");
		find("user-" + ayse.getId());
		assertHidden("user-" + mehmet.getId());

		openUsers();
		type("search", mehmet.getEmail());
		waitForText("result-count", "1 kullanıcı bulundu");
		find("user-" + mehmet.getId());

		driver.navigate().refresh();
		waitForText("result-count", "1 kullanıcı bulundu");
		assertThat(find("search").getDomProperty("value")).isEqualTo(mehmet.getEmail());
	}

	@Test
	@DisplayName("Aramaya uyan kullanıcı yoksa bu yazar, sayı görünmez (FR-61)")
	void showsNoResult() {
		save("Ayşe Örnek", UserRole.PLAYER);
		openUsers();

		type("search", "olmayan");

		waitForText("empty", "Kullanıcı bulunamadı");
		assertHidden("result-count");
	}

	@Test
	@DisplayName("Henüz kimse kayıt olmadıysa liste boş görünür")
	void showsEmptyList() {
		openUsers();

		waitForText("empty", "Henüz kullanıcı yok");
	}

	@Test
	@DisplayName("İlk 20 kullanıcıdan sonrası, listenin sonuna gelince yüklenir")
	void loadsMoreUsers() {
		for (int number = 10; number < 35; number++) {
			save("Kişi " + number, UserRole.PLAYER);
		}
		User last = save("Zeki Örnek", UserRole.PLAYER);
		openUsers();
		find("list");
		assertHidden("user-" + last.getId());

		driver.executeScript("window.scrollTo(0, document.body.scrollHeight)");

		find("user-" + last.getId());
	}

	@Test
	@DisplayName("Askıya alınan oyuncunun oturumu kapanır ve yeniden giriş yapamaz (FR-61)")
	void suspendsPlayer() {
		User player = save("Burak Örnek", UserRole.PLAYER);
		givePassword(player);
		String playerToken = testUsers.login(player).replace("Bearer ", "");
		openUsers();

		click("user-" + player.getId());
		waitForText("status-dialog", "Aktif");
		click("suspend");
		waitForText("confirm-dialog", "Burak Örnek askıya alınsın mı?");
		waitForText("confirm-dialog", "Açık ilanı kapanır, cevaplanmamış istekleri düşer.");
		click("confirm");
		waitForText("strip", "Burak Örnek askıya alındı.");
		waitUntilGone("confirm-dialog");
		waitForText("status-" + player.getId(), "Askıda");

		// Oyuncunun daha önce açılmış oturumu
		driver.executeScript("localStorage.setItem('sahabul.token', arguments[0])", playerToken);
		open("/bookings");
		waitForAddress("/login");
		type("field-email", player.getEmail());
		type("field-password", PASSWORD);
		click("submit");
		waitForText("error-password", "Hesabın askıya alındı.");
	}

	@Test
	@DisplayName("Onay penceresinde vazgeçilirse hesap askıya alınmaz (FR-61)")
	void cancelsSuspension() {
		User player = save("Burak Örnek", UserRole.PLAYER);
		openUsers();

		click("user-" + player.getId());
		click("suspend");
		click("cancel");

		waitUntilGone("confirm-dialog");
		assertHidden("status-" + player.getId());
		assertThat(userRepository.findById(player.getId()).orElseThrow().getSuspendedAt()).isNull();
	}

	@Test
	@DisplayName("Yeniden açılan hesapla giriş yapılır (FR-61)")
	void reactivatesPlayer() {
		User player = save("Burak Örnek", UserRole.PLAYER);
		player.setSuspendedAt(Instant.now());
		givePassword(player);
		openUsers();

		waitForText("status-" + player.getId(), "Askıda");
		click("user-" + player.getId());
		waitForText("user-note", "askıya alındı");
		waitForText("reactivate-info", "Kapanan ilanı yeniden açılmaz.");
		click("reactivate");
		waitForText("strip", "Burak Örnek yeniden açıldı.");
		waitUntilGone("user-dialog");
		assertHidden("status-" + player.getId());

		click("logout");
		waitForAddress("/login");
		type("field-email", player.getEmail());
		type("field-password", PASSWORD);
		click("submit");
		waitForAddress("/pitches");
	}

	@Test
	@DisplayName("Doğrulanmamış ve pasif hesabın durumu yazar; askıdan dönen hesap eski durumuna döner (FR-61)")
	void showsAccountStatus() {
		User unverified = save("Ali Örnek", UserRole.PLAYER);
		unverified.setStatus(UserStatus.UNVERIFIED);
		userRepository.save(unverified);
		User passive = save("Veli Örnek", UserRole.EMPLOYEE);
		passive.setStatus(UserStatus.PASSIVE);
		passive.setSuspendedAt(Instant.now());
		userRepository.save(passive);
		openUsers();

		waitForText("status-" + unverified.getId(), "Doğrulanmamış");
		waitForText("status-" + passive.getId(), "Askıda");
		click("user-" + passive.getId());
		click("reactivate");

		waitForText("status-" + passive.getId(), "Pasif");
	}

	@Test
	@DisplayName("Askının etkisi onaylı sahipte sahaları da anlatır, başvurusu bekleyen sahipte anlatmaz (FR-70)")
	void explainsEffectOnOwner() {
		User approved = testBusinesses.create().getOwner();
		User pending = testBusinesses.create(BusinessStatus.PENDING).getOwner();
		openUsers();

		click("user-" + approved.getId());
		click("suspend");
		waitForText("confirm-dialog", "Sahaları oyunculara görünmez, yeni rezervasyon alınmaz.");
		click("cancel");
		waitUntilGone("confirm-dialog");

		click("user-" + pending.getId());
		click("suspend");
		waitForText("confirm-dialog", "Oturumu hemen kapanır ve giriş yapamaz.");
		assertThat(find("confirm-dialog").getText()).doesNotContain("Sahaları");
	}

	@Test
	@DisplayName("İşlem yapılamazsa hata pencerede yazar; pencere kapanınca liste yenilenir")
	void showsErrorInDialog() {
		User player = save("Burak Örnek", UserRole.PLAYER);
		openUsers();
		click("user-" + player.getId());
		click("suspend");
		// Hesap, pencere açıkken silinir
		userRepository.delete(player);

		click("confirm");

		waitForText("dialog-error", "Yeniden dene.");
		click("cancel");
		waitForText("empty", "Henüz kullanıcı yok");
	}

	@Test
	@DisplayName("Askıya alma sürerken arama değişirse yeni listede de kullanıcı askıda görünür (FR-61)")
	void showsSuspensionWhenSearchChanges() {
		User player = save("Burak Örnek", UserRole.PLAYER);
		openUsers();
		click("user-" + player.getId());
		click("suspend");
		// Yavaş internet: askı isteği ve ilk arama cevabı, aşağıda izin verilene kadar bekler
		driver.executeScript("""
				const send = window.fetch
				window.fetch = async (path, options) => {
					if (path.endsWith('/suspend')) await new Promise((go) => { window.sendSuspend = go })
					const answer = await send(path, options)
					if (path.includes('search=') && !window.showOldList) {
						await new Promise((go) => { window.showOldList = go })
					}
					return answer
				}
				""");

		click("confirm");
		// Pencere açıkken arama alanına tıklanamaz; yazılmış gibi yapılır
		driver.executeScript("""
				const field = document.querySelector("[data-testid='search']")
				Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set.call(field, 'burak')
				field.dispatchEvent(new Event('input', { bubbles: true }))
				""");
		// Arama cevabı, hesap askıya alınmadan önce okundu
		await().until(() -> (Boolean) driver.executeScript("return window.showOldList !== undefined"));
		driver.executeScript("window.sendSuspend()");

		waitForText("strip", "Burak Örnek askıya alındı.");
		waitForText("result-count", "1 kullanıcı bulundu");
		waitForText("status-" + player.getId(), "Askıda");
	}

	private User save(String fullName, UserRole role) {
		User user = testUsers.create(role);
		user.setFullName(fullName);
		return userRepository.save(user);
	}

	private void openUsers() {
		loginAs(admin);
		open("/users");
	}

	private void assertHidden(String testId) {
		assertThat(driver.findElements(By.cssSelector("[data-testid='" + testId + "']"))).isEmpty();
	}

}
