package com.sahabul.e2e.report;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.support.BrowserTestBase;
import com.sahabul.util.TurkeyTime;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebElement;

/** Ekran 21: sahibin doluluk ve gelir raporu. Test sahası her gün 10:00-00:00 açıktır. */
class ReportsPageTest extends BrowserTestBase {

	/** Geçmişte kalan bir pazartesi. */
	private static final LocalDate MONDAY = LocalDate.of(2026, 1, 12);

	private static final String MONDAY_REPORT = "/reports?from=2026-01-12&to=2026-01-12";

	private final LocalDate today = LocalDate.now(TurkeyTime.ZONE);

	private Business business;

	@BeforeEach
	void prepareBusiness() {
		business = testBusinesses.create();
		loginAs(business.getOwner());
	}

	@Test
	@DisplayName("Sahip doluluğu, kapatılan saatleri ve geliri görür (FR-59, FR-60)")
	void showsOccupancyAndIncome() {
		Pitch pitch = testBusinesses.addPublishedPitch(business);
		testBusinesses.addPaidBooking(pitch, TurkeyTime.at(MONDAY, 20));
		testBusinesses.addPhoneBooking(pitch, TurkeyTime.at(MONDAY, 21));
		testBusinesses.addPhoneBooking(pitch, TurkeyTime.at(MONDAY, 22));
		testBusinesses.addClosure(pitch, TurkeyTime.at(MONDAY, 10));

		open(MONDAY_REPORT);

		waitForText("percent", "%23");
		waitForText("occupancy-note", "13 açık saatin 3'ü doldu. 1 kapatılmış saat sayılmadı.");
		waitForText("income-app", "1 rezervasyon, iadeler düşülmüş");
		waitForText("income-app", "1.500 TL");
		waitForText("income-phone", "2 rezervasyon, tesiste ödenir");
		waitForText("income-phone", "3.000 TL");
		waitForText("income-total", "4.500 TL");
	}

	@Test
	@DisplayName("Tabloda dolu saat 100, boş saat 0, açık olunmayan gün çizgidir (FR-59)")
	void showsTable() {
		Pitch pitch = testBusinesses.addPublishedPitch(business);
		testBusinesses.addBooking(pitch, TurkeyTime.at(MONDAY, 20));

		open(MONDAY_REPORT);

		assertThat(find("cell-20-1").getText()).isEqualTo("100");
		assertThat(find("cell-21-1").getText()).isEqualTo("0");
		// Aralıkta salı yok
		assertThat(find("cell-20-2").getText()).isEqualTo("–");
		assertHidden("hour-9");
	}

	@Test
	@DisplayName("Saha seçilince yalnız o sahanın raporu görünür; seçim yenileyince kalır (FR-59)")
	void selectsPitch() {
		Pitch first = testBusinesses.addPublishedPitch(business, "A Sahası");
		Pitch second = testBusinesses.addPublishedPitch(business, "B Sahası");
		testBusinesses.addBooking(first, TurkeyTime.at(MONDAY, 20));
		open(MONDAY_REPORT);
		waitForText("occupancy-note", "28 açık saatin 1'i doldu.");

		select("field-pitch", "B Sahası");
		waitForText("occupancy-note", "14 açık saatin hiçbiri dolmadı.");
		driver.navigate().refresh();
		waitForText("occupancy-note", "14 açık saatin hiçbiri dolmadı.");
		assertThat(find("field-pitch").getDomProperty("value")).isEqualTo(second.getId().toString());

		select("field-pitch", "Bütün sahalar");
		waitForText("occupancy-note", "28 açık saatin 1'i doldu.");
	}

	@Test
	@DisplayName("Adreste başka işletmenin sahası veya olmayan bir saha varsa bütün sahaların raporu açılır (FR-59)")
	void ignoresUnknownPitch() {
		testBusinesses.addPublishedPitch(business, "A Sahası");
		testBusinesses.addPublishedPitch(business, "B Sahası");
		Pitch other = testBusinesses.addPublishedPitch(testBusinesses.create());

		open(MONDAY_REPORT + "&pitch=" + other.getId());

		waitForText("occupancy-note", "28 açık saatin hiçbiri dolmadı.");
		assertThat(find("field-pitch").getDomProperty("value")).isEqualTo("all");
		open(MONDAY_REPORT + "&pitch=999999");
		waitForText("occupancy-note", "28 açık saatin hiçbiri dolmadı.");
	}

	@Test
	@DisplayName("Tarih listeden seçilir; yenileyince kalır (FR-59)")
	void selectsPeriod() {
		testBusinesses.addPublishedPitch(business);
		int openHours = today.minusMonths(1).lengthOfMonth() * 14;
		open(MONDAY_REPORT);
		waitForText("occupancy-note", "14 açık saatin");
		// Tek sahası olanda saha alanı yoktur
		assertHidden("field-pitch");

		select("field-period", "Geçen ay");

		waitForText("occupancy-note", openHours + " açık saatin");
		driver.navigate().refresh();
		waitForText("occupancy-note", openHours + " açık saatin");
		assertThat(find("field-period").getDomProperty("value")).isEqualTo("last-month");
	}

	@Test
	@DisplayName("Rapor yüklenince tarih alanı yerinde kalır; açılmış liste kapanmaz")
	void keepsDateFieldWhileLoading() {
		testBusinesses.addPublishedPitch(business);
		// Alan, rapor gelmeden bulunabilsin diye cevaplar yarım saniye geciktirilir
		driver.executeCdpCommand("Network.enable", Map.of());
		driver.executeCdpCommand("Network.emulateNetworkConditions",
				Map.of("offline", false, "latency", 500, "downloadThroughput", -1, "uploadThroughput", -1));
		open(MONDAY_REPORT);

		WebElement dateField = find("field-period");
		waitForText("occupancy-note", "14 açık saatin");

		// Alan baştan çizilseydi eski öğe sayfada olmazdı
		assertThat(dateField.isDisplayed()).isTrue();
	}

	@Test
	@DisplayName("Rapor, tarih seçilmemişse bu ayın 1'inden başlar (FR-59)")
	void startsWithThisMonth() {
		assertFirstDay("/reports", today.withDayOfMonth(1));
	}

	@Test
	@DisplayName("Bu hafta pazartesiden başlar (FR-59)")
	void startsWeekOnMonday() {
		assertFirstDay("/reports?period=this-week", today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)));
	}

	@Test
	@DisplayName("Son 30 gün bugünü de sayar (FR-59)")
	void countsTodayInLastDays() {
		assertFirstDay("/reports?period=last-30-days", today.minusDays(29));
	}

	@Test
	@DisplayName("Geçen ay, ayın ilk ve son gününü sayar; bu ayı saymaz (FR-59)")
	void countsWholeLastMonth() {
		Pitch pitch = testBusinesses.addPublishedPitch(business);
		LocalDate thisMonth = today.withDayOfMonth(1);
		testBusinesses.addBooking(pitch, TurkeyTime.at(thisMonth, 0));
		testBusinesses.addBooking(pitch, TurkeyTime.at(thisMonth.minusDays(1), 23));
		testBusinesses.addBooking(pitch, TurkeyTime.at(thisMonth.minusMonths(1), 0));
		testBusinesses.addBooking(pitch, TurkeyTime.at(thisMonth.minusMonths(1).minusDays(1), 23));

		open("/reports?period=last-month");

		waitForText("income-app", "2 rezervasyon");
	}

	@Test
	@DisplayName("Aralık takvimden seçilir: önce başlangıç, sonra bitiş (FR-59)")
	void selectsRange() {
		testBusinesses.addPublishedPitch(business);
		open(MONDAY_REPORT);
		select("field-period", "Aralık seç");
		waitForText("range-note", "12 Ocak 2026");

		click("day-2026-01-20");
		click("day-2026-01-22");
		waitForText("range-note", "20 Ocak 2026 – 22 Ocak 2026");
		click("apply-range");

		waitUntilGone("range-dialog");
		waitForText("occupancy-note", "42 açık saatin");
		waitForText("field-period", "20–22 Ocak 2026");
	}

	@Test
	@DisplayName("Aralıkta üçüncü seçim ve başlangıçtan önceki gün yeni başlangıçtır; tek gün de uygulanır (FR-59)")
	void restartsRange() {
		testBusinesses.addPublishedPitch(business);
		open("/reports?from=2026-01-12&to=2026-01-14");
		select("field-period", "Aralık seç");

		// Açılıştaki aralık tamamdır; ilk basılan gün yeni başlangıçtır
		click("day-2026-01-20");
		waitForText("range-note", "20 Ocak 2026");
		click("day-2026-01-18");
		click("day-2026-01-19");
		waitForText("range-note", "18 Ocak 2026 – 19 Ocak 2026");
		click("day-2026-01-25");
		click("apply-range");

		waitForText("occupancy-note", "14 açık saatin");
		waitForText("field-period", "25 Ocak 2026");
	}

	@Test
	@DisplayName("Gelecek gün seçilemez; pencere uygulanmadan kapatılırsa önceki aralık kalır (FR-59)")
	void keepsRangeWhenClosed() {
		testBusinesses.addPublishedPitch(business);
		open("/reports?from=2026-01-12&to=" + today);
		select("field-period", "Aralık seç");

		// Takvim son günün, yani bugünün ayıyla açılır
		assertThat(find("day-" + today).isEnabled()).isTrue();
		assertThat(find("next-month").isEnabled()).isFalse();
		LocalDate tomorrow = today.plusDays(1);
		if (tomorrow.getMonth() == today.getMonth()) {
			assertThat(find("day-" + tomorrow).isEnabled()).isFalse();
		}
		click("day-" + today);
		driver.switchTo().activeElement().sendKeys(Keys.ESCAPE);

		waitUntilGone("range-dialog");
		assertThat(driver.getCurrentUrl()).endsWith("/reports?from=2026-01-12&to=" + today);
	}

	@Test
	@DisplayName("Saha seçilen tarihlerde açık değilse bu yazar; tarih değiştirilebilir (FR-59)")
	void explainsClosedDays() {
		testBusinesses.addPublishedPitch(business);

		// Çalışma saatleri 1 Ocak 2026'da başlar
		open("/reports?from=2025-12-01&to=2025-12-31");

		waitForText("empty", "Bu aralıkta veri yok");
		find("field-period");
	}

	@Test
	@DisplayName("Sahası olmayan sahibe saha eklemesi söylenir; seçim alanları görünmez")
	void explainsNoPitch() {
		open("/reports");

		waitForText("empty", "Henüz sahan yok");
		assertHidden("field-period");
		assertHidden("field-pitch");
	}

	/** Aralığın ilk gününün 00:00'ı sayılır, ondan bir saat önceki sayılmaz. */
	private void assertFirstDay(String address, LocalDate firstDay) {
		Pitch pitch = testBusinesses.addPublishedPitch(business);
		testBusinesses.addBooking(pitch, TurkeyTime.at(firstDay, 0));
		testBusinesses.addBooking(pitch, TurkeyTime.at(firstDay.minusDays(1), 23));

		open(address);

		waitForText("income-app", "1 rezervasyon");
	}

	private void assertHidden(String testId) {
		assertThat(driver.findElements(By.cssSelector("[data-testid='" + testId + "']"))).isEmpty();
	}

}
