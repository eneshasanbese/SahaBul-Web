package com.sahabul.e2e.pitch;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.enums.UserRole;
import com.sahabul.support.BrowserTestBase;
import com.sahabul.support.TestPhotos;
import com.sahabul.util.TurkeyTime;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openqa.selenium.By;

/** Ekran 19, Bilgiler sekmesi: saha bilgileri, yayın durumu ve fotoğraflar. */
class PitchInfoPageTest extends BrowserTestBase {

	private final LocalDate inTwoDays = LocalDate.now(TurkeyTime.ZONE).plusDays(2);

	@TempDir
	private Path folder;

	private Business business;

	private Pitch pitch;

	@BeforeEach
	void preparePitch() {
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
	}

	// Bilgiler

	@Test
	@DisplayName("Çalışan saha bilgilerini değiştirir; yayın durumunu ve fiyatları göremez (FR-15, FR-17)")
	void updatesInfoAsEmployee() {
		loginAs(testBusinesses.hire(business));
		openPitch();

		type("field-name", " Yeni");
		click("pitchType-open");
		click("field-hasParking");
		click("submit");
		waitForText("strip", "Değişiklikler kaydedildi.");

		openPitch();
		assertThat(find("field-name").getAttribute("value")).isEqualTo("A Sahası Yeni");
		assertThat(find("field-hasParking").isSelected()).isTrue();
		assertThat(find("pitchType-open").findElement(By.tagName("input")).isSelected()).isTrue();
		assertThat(driver.findElements(By.cssSelector("[data-testid='publish-card']"))).isEmpty();
		assertThat(driver.findElements(By.cssSelector("[data-testid='tab-prices']"))).isEmpty();
	}

	@Test
	@DisplayName("Kaydedilmemiş değişiklik varken sekme değiştirmeden önce sorulur")
	void asksBeforeLeavingUnsavedChanges() {
		loginAs(business.getOwner());
		openPitch();
		type("field-name", " Yeni");

		click("tab-prices");
		waitForText("confirm-dialog", "Bilgilerde yaptığın değişiklik silinir.");
		click("cancel");
		assertThat(find("field-name").getAttribute("value")).isEqualTo("A Sahası Yeni");

		click("tab-prices");
		click("confirm");
		find("prices-form");
	}

	// Yayın durumu

	@Test
	@DisplayName("Sahip sahayı yayından kaldırır; oyuncu sahayı göremez (FR-15)")
	void unpublishesPitch() {
		loginAs(business.getOwner());
		openPitch();
		click("unpublish");
		waitForText("confirm-dialog", "Saha yayından kaldırılsın mı?");
		click("confirm");
		waitForText("publish-card", "Oyuncular sahayı görmez.");

		loginAs(testUsers.create(UserRole.PLAYER));
		open("/pitches/" + pitch.getId());
		waitForText("pitch-hidden", "Saha şu an yayında değil");
	}

	@Test
	@DisplayName("Gelecekte rezervasyonu olan saha yayından kaldırılamaz, rezervasyon gösterilir (FR-21)")
	void keepsPitchWithBookingPublished() {
		Booking booking = testBusinesses.addBooking(pitch, TurkeyTime.at(inTwoDays, 20));
		loginAs(business.getOwner());
		openPitch();

		click("unpublish");
		click("confirm");

		waitForText("conflict-dialog", "Saha yayından kaldırılamadı");
		waitForText("conflict-" + booking.getId(), booking.getPlayer().getFullName());
		click("close-conflicts");
		waitForText("publish-card", "Oyuncular sahayı görür ve saat ayırabilir.");
	}

	// Fotoğraflar

	@Test
	@DisplayName("Büyük PNG küçültülüp yüklenir; ikinci fotoğraf kapak yapılır, sonra silinir (FR-15)")
	void managesPhotos() throws IOException {
		loginAs(business.getOwner());
		openPitch();

		choosePhoto(TestPhotos.png(3000, 2000));
		waitForText("photo-count", "1/5");
		choosePhoto(TestPhotos.jpeg(800, 600));
		waitForText("photo-count", "2/5");
		String secondPhoto = photoAddress("photo-2");

		click("photo-2");
		click("make-cover");
		waitForText("photo-1", "Kapak");
		assertThat(photoAddress("photo-1")).isEqualTo(secondPhoto);

		click("photo-1");
		click("delete-photo");
		waitForText("confirm-dialog", "Fotoğraf silinsin mi?");
		click("confirm");
		waitForText("photo-count", "1/5");
		assertThat(photoAddress("photo-1")).isNotEqualTo(secondPhoto);
	}

	@Test
	@DisplayName("Resim olmayan dosya yüklenmez, nedeni yazılır")
	void rejectsUnreadablePhoto() throws IOException {
		loginAs(business.getOwner());
		openPitch();

		choosePhoto("Bu bir resim değil.".getBytes());

		waitForText("strip", "Bu fotoğraf açılamadı. Başka bir fotoğraf seç.");
		waitForText("photo-count", "0/5");
	}

	@Test
	@DisplayName("Beşinci fotoğraftan sonra yenisi eklenemez (FR-15)")
	void hidesAddButtonAfterFivePhotos() throws IOException {
		loginAs(business.getOwner());
		openPitch();

		for (int count = 1; count <= 5; count++) {
			choosePhoto(TestPhotos.jpeg(400, 300));
			waitForText("photo-count", count + "/5");
		}

		waitUntilGone("add-photo");
	}

	private void openPitch() {
		open("/my-pitches/" + pitch.getId());
	}

	/** Dosya alanı, "Ekle" kutusunun üstünde saydam durur; bu yüzden görünmesi beklenmez. */
	private void choosePhoto(byte[] photo) throws IOException {
		Path file = Files.write(folder.resolve("foto"), photo);
		find("add-photo").findElement(By.tagName("input")).sendKeys(file.toString());
	}

	private String photoAddress(String testId) {
		return find(testId).findElement(By.tagName("img")).getAttribute("src");
	}

}
