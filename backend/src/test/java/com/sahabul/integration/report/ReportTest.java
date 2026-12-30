package com.sahabul.integration.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkeyTime;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class ReportTest {

	/** Sahaların çalışma saatlerinin başladığı, raporlardan çok önceki gün. */
	private static final LocalDate LONG_AGO = LocalDate.of(2026, 1, 1);

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private JdbcTemplate jdbc;

	private Business business;

	/** Çalışma saatini her test kendisi girer. */
	private Pitch pitch;

	private String ownerLogin;

	/** Testlerde "bugün". */
	private LocalDate monday;

	/** Geçen haftanın pazartesisi. */
	private LocalDate lastMonday;

	/** Her test pazartesi 12:30'da başlar; 12:00 saati oynanmaktadır. */
	@BeforeEach
	void savePitch() {
		jdbc.execute("TRUNCATE users CASCADE");
		monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		lastMonday = monday.minusDays(7);
		clock.set(slot(monday, 12).plusSeconds(30 * 60));
		business = testBusinesses.create();
		pitch = testBusinesses.addPitch(business);
		ownerLogin = testUsers.login(business.getOwner());
	}

	// Doluluk

	@Test
	@DisplayName("Geçen haftanın açık, dolu ve kapalı saatleri sayılır; yalnız kesinleşen rezervasyon doludur (FR-59)")
	void countsLastWeek() throws Exception {
		openEveryDay(pitch, LONG_AGO, 16, 2);
		saveMixedWeek();

		// 7 gün × 10 saatten ikisi kapatılmıştır
		assertHours(report(lastMonday, lastMonday.plusDays(6)), 68, 3, 2, 4);
	}

	@Test
	@DisplayName("Dağılımda gece saati kendi takvim gününde, kapatılmış hücre boş, dolmamış hücre 0'dır (FR-59)")
	void showsDistribution() throws Exception {
		openEveryDay(pitch, LONG_AGO, 16, 2);
		saveMixedWeek();

		ResultActions report = report(lastMonday, lastMonday.plusDays(6));

		report.andExpect(jsonPath("$.occupancy[*].hour", contains(0, 1, 16, 17, 18, 19, 20, 21, 22, 23)));
		assertThat(percentsOf(report, 1)).containsExactly(0, 0, 100, 0, 0, 0, 0);
		assertThat(percentsOf(report, 18)).containsExactly(0, 0, 0, 0, null, 0, 0);
		assertThat(percentsOf(report, 20)).containsExactly(100, 0, 0, 0, 0, 0, 0);
		assertThat(percentsOf(report, 22)).containsExactly(0, 0, 0, 0, 0, 0, 0);
		assertThat(percentsOf(report, 23)).containsExactly(0, 0, 0, 0, 0, 0, 100);
	}

	@Test
	@DisplayName("İlk günün 00:00 ve son günün 23:00 saati sayılır; bir saat öncesi ve sonrası sayılmaz (FR-59, FR-60)")
	void includesWholeDays() throws Exception {
		openEveryDay(pitch, LONG_AGO, 0, 0);
		LocalDate tuesday = lastMonday.plusDays(1);
		LocalDate wednesday = lastMonday.plusDays(2);
		pay(testBusinesses.addBooking(pitch, slot(lastMonday, 23)), "1");
		pay(testBusinesses.addBooking(pitch, slot(tuesday, 0)), "10");
		pay(testBusinesses.addBooking(pitch, slot(wednesday, 23)), "100");
		pay(testBusinesses.addBooking(pitch, slot(wednesday.plusDays(1), 0)), "1000");
		testBusinesses.addClosure(pitch, slot(lastMonday, 22));
		testBusinesses.addClosure(pitch, slot(wednesday.plusDays(1), 1));

		ResultActions report = report(tuesday, wednesday);

		assertHours(report, 48, 2, 0, 4);
		assertIncome(report, 2, "110", 0, "0", "110");
	}

	@Test
	@DisplayName("Aralığın ilk ve son saatindeki kapatmalar da sayılır (FR-59)")
	void countsClosuresAtEdges() throws Exception {
		openEveryDay(pitch, LONG_AGO, 0, 0);
		testBusinesses.addClosure(pitch, slot(lastMonday, 0));
		testBusinesses.addClosure(pitch, slot(lastMonday, 23));

		assertHours(report(lastMonday, lastMonday), 22, 0, 2, 0);
	}

	@Test
	@DisplayName("Bugün oynanan saat doluyken de boşken de kapatılmışken de sayılır, sonraki saat sayılmaz (FR-59)")
	void countsCurrentHour() throws Exception {
		openEveryDay(pitch, LONG_AGO, 0, 0);
		assertHours(report(monday, monday), 13, 0, 0, 0);

		testBusinesses.addClosure(pitch, slot(monday, 12));
		testBusinesses.addClosure(pitch, slot(monday, 13));
		assertHours(report(monday, monday), 12, 0, 1, 0);

		jdbc.update("DELETE FROM slot_closures");
		testBusinesses.addPhoneBooking(pitch, slot(monday, 12));
		testBusinesses.addPhoneBooking(pitch, slot(monday, 13));
		assertHours(report(monday, monday), 13, 1, 0, 8);
	}

	@Test
	@DisplayName("Bitiş tarihi ileride olunca sonuç bugünküyle aynıdır; bütünüyle ilerideki aralık boştur (FR-59)")
	void ignoresFuture() throws Exception {
		openEveryDay(pitch, LONG_AGO, 0, 0);
		testBusinesses.addPhoneBooking(pitch, slot(monday, 12));
		testBusinesses.addPhoneBooking(pitch, slot(monday.plusDays(1), 12));

		assertHours(report(monday, monday.plusDays(1)), 13, 1, 0, 8);
		assertHours(report(monday, monday.plusYears(1)), 13, 1, 0, 8);
		assertHours(report(monday.plusDays(1), monday.plusDays(3)), 0, 0, 0, null);
	}

	@Test
	@DisplayName("Her gün, o gün geçerli olan çalışma saatleriyle sayılır (FR-59)")
	void usesHoursOfEachDay() throws Exception {
		openEveryDay(pitch, monday.minusDays(20), 10, 20);
		openEveryDay(pitch, monday.minusDays(10), 18, 2);
		openEveryDay(pitch, monday.minusDays(5), null, null);
		openEveryDay(pitch, monday.plusDays(5), 0, 0);

		// Saat girilmeden önceki günler açık sayılmaz
		assertHours(report(monday.minusDays(30), monday.minusDays(21)), 0, 0, 0, null);
		assertHours(report(monday.minusDays(30), monday.minusDays(11)), 100, 0, 0, 0);
		// İlk günde yalnız 18-23 vardır; gece 00 ve 01 sonraki günden başlar
		assertHours(report(monday.minusDays(10), monday.minusDays(10)), 6, 0, 0, 0);
		assertHours(report(monday.minusDays(9), monday.minusDays(6)), 32, 0, 0, 0);
		// Kapalı haftanın ilk gününde önceki günden taşan iki saat kalır
		assertHours(report(monday.minusDays(5), monday), 2, 0, 0, 0);
		assertHours(report(monday.minusDays(30), monday), 140, 0, 0, 0);
	}

	@Test
	@DisplayName("Çalışma saatlerinin dışında kalmış rezervasyon açık ve dolu sayılır (FR-59)")
	void countsBookingOutsideHours() throws Exception {
		openEveryDay(pitch, LONG_AGO, 18, 20);
		testBusinesses.addBooking(pitch, slot(lastMonday, 12));

		ResultActions report = report(lastMonday, lastMonday);

		assertHours(report, 3, 1, 0, 33);
		report.andExpect(jsonPath("$.occupancy[*].hour", contains(12, 18, 19)));
		assertThat(percentsOf(report, 12)).containsExactly(100, null, null, null, null, null, null);
	}

	@Test
	@DisplayName("Hem rezervasyonu hem kapatması olan saat dolu sayılır (FR-59)")
	void countsBookingOverClosure() throws Exception {
		openEveryDay(pitch, LONG_AGO, 18, 20);
		testBusinesses.addBooking(pitch, slot(lastMonday, 18));
		testBusinesses.addClosure(pitch, slot(lastMonday, 18));

		assertHours(report(lastMonday, lastMonday), 2, 1, 0, 50);
	}

	@Test
	@DisplayName("Kapalı günde kalmış tek rezervasyon %100 doluluktur (FR-59)")
	void countsBookingOnClosedDay() throws Exception {
		openEveryDay(pitch, LONG_AGO, null, null);
		testBusinesses.addPhoneBooking(pitch, slot(lastMonday, 0));

		assertHours(report(lastMonday, lastMonday), 1, 1, 0, 100);
	}

	@Test
	@DisplayName("Bütün açık saatler kapatılmışsa yüzde yoktur, kapatılan saatler yine yazar (FR-59)")
	void hasNoPercentWhenAllClosed() throws Exception {
		openEveryDay(pitch, LONG_AGO, 18, 20);
		testBusinesses.addClosure(pitch, slot(lastMonday, 18));
		testBusinesses.addClosure(pitch, slot(lastMonday, 19));

		ResultActions report = report(lastMonday, lastMonday);

		assertHours(report, 0, 0, 2, null);
		report.andExpect(jsonPath("$.occupancy", empty()));
	}

	// Sahalar

	@Test
	@DisplayName("Saha seçilmezse işletmenin bütün sahaları toplanır; başka işletme karışmaz (FR-59, FR-60)")
	void addsAllPitches() throws Exception {
		LocalDate tuesday = lastMonday.plusDays(1);
		openEveryDay(pitch, LONG_AGO, 18, 20);
		// Bu saha salı günü açılmıştır; pazartesisi sayılmaz
		Pitch newPitch = testBusinesses.addPitch(business, "1 Numaralı Saha");
		openEveryDay(newPitch, tuesday, 18, 20);
		Pitch otherPitch = testBusinesses.addPitch(testBusinesses.create());
		openEveryDay(otherPitch, LONG_AGO, 18, 20);
		pay(testBusinesses.addBooking(pitch, slot(tuesday, 18)), "100");
		pay(testBusinesses.addBooking(newPitch, slot(tuesday, 18)), "20");
		addPhoneBooking(newPitch, slot(tuesday, 19), "5");
		pay(testBusinesses.addBooking(otherPitch, slot(tuesday, 18)), "3000");
		testBusinesses.addClosure(pitch, slot(tuesday, 19));
		testBusinesses.addClosure(otherPitch, slot(tuesday, 19));

		ResultActions all = report(lastMonday, tuesday);
		assertHours(all, 5, 3, 1, 60);
		assertIncome(all, 2, "120", 1, "5", "125");
		assertThat(percentsOf(all, 18)).containsExactly(0, 100, null, null, null, null, null);

		ResultActions selected = report(lastMonday, tuesday, newPitch);
		assertHours(selected, 2, 2, 0, 100);
		assertIncome(selected, 1, "20", 1, "5", "25");
	}

	@Test
	@DisplayName("Tek saha seçilse de işletmenin bütün sahaları ekleniş sırasıyla listelenir (FR-59)")
	void listsAllPitches() throws Exception {
		Pitch secondPitch = testBusinesses.addPitch(business, "1 Numaralı Saha");
		testBusinesses.addPitch(testBusinesses.create(), "Başka Saha");
		int firstId = pitch.getId().intValue();
		int secondId = secondPitch.getId().intValue();

		for (ResultActions report : List.of(report(lastMonday, monday), report(lastMonday, monday, secondPitch))) {
			report.andExpect(jsonPath("$.pitches[*].id", contains(firstId, secondId)))
					.andExpect(jsonPath("$.pitches[*].name", contains("A Sahası", "1 Numaralı Saha")));
		}
	}

	@Test
	@DisplayName("Sahası olmayan işletmenin raporu boştur (FR-59)")
	void reportsBusinessWithoutPitch() throws Exception {
		jdbc.update("DELETE FROM pitches");

		ResultActions report = report(lastMonday, monday);

		assertHours(report, 0, 0, 0, null);
		assertIncome(report, 0, "0", 0, "0", "0");
		report.andExpect(jsonPath("$.pitches", empty())).andExpect(jsonPath("$.occupancy", empty()));
	}

	@Test
	@DisplayName("Rastgele doldurulmuş iki sahanın raporu, takvimdeki başlamış saatlerle aynıdır (FR-59)")
	void matchesCalendar() throws Exception {
		LocalDate firstDay = monday.minusDays(20);
		Pitch secondPitch = testBusinesses.addPitch(business, "1 Numaralı Saha");
		// Sabit sayı, her koşuda aynı saatleri üretir
		Random random = new Random(36);
		for (Pitch filledPitch : List.of(pitch, secondPitch)) {
			fillRandomly(filledPitch, firstDay, random);
		}

		// Takvimdeki açık ve dolu saatler, saate ve haftanın gününe göre sayılır
		int[][] open = new int[24][7];
		int[][] booked = new int[24][7];
		int closed = 0;
		for (Pitch calendarPitch : List.of(pitch, secondPitch)) {
			for (LocalDate day = firstDay; !day.isAfter(monday); day = day.plusDays(1)) {
				for (Map<String, Object> slot : startedSlots(calendarPitch, day)) {
					int hour = TurkeyTime.hourOf(Instant.parse((String) slot.get("startsAt")));
					int column = day.getDayOfWeek().getValue() - 1;
					if (slot.get("type").equals("CLOSED")) {
						closed++;
						continue;
					}
					open[hour][column]++;
					if (!slot.get("type").equals("FREE")) {
						booked[hour][column]++;
					}
				}
			}
		}

		ResultActions report = report(firstDay, monday);
		int openTotal = 0;
		int bookedTotal = 0;
		for (int hour = 0; hour < 24; hour++) {
			List<Integer> percents = new ArrayList<>();
			for (int column = 0; column < 7; column++) {
				openTotal += open[hour][column];
				bookedTotal += booked[hour][column];
				percents.add(percent(booked[hour][column], open[hour][column]));
			}
			assertThat(percentsOf(report, hour)).as("saat " + hour).isEqualTo(percents);
		}
		assertThat(closed).isPositive();
		assertHours(report, openTotal, bookedTotal, closed, percent(bookedTotal, openTotal));
	}

	@Test
	@DisplayName("Beş sahanın bir yıllık raporu, tek sahanın üç günlük raporu kadar sorgu çalıştırır")
	void usesSameQueryCount() throws Exception {
		openEveryDay(pitch, monday.minusYears(1), 10, 0);
		testBusinesses.addPhoneBooking(pitch, slot(monday.minusDays(1), 20));
		// İlk istek oturumun son kullanım zamanını da yazabilir; sayıma girmez
		report(monday, monday);
		long queriesForOnePitch = countQueries(monday.minusDays(2));

		for (int i = 0; i < 4; i++) {
			Pitch newPitch = testBusinesses.addPitch(business, "Saha " + i);
			openEveryDay(newPitch, monday.minusYears(1), 10, 0);
			testBusinesses.addClosure(newPitch, slot(lastMonday, 20));
			for (int day = 1; day <= 5; day++) {
				testBusinesses.addPhoneBooking(newPitch, slot(monday.minusDays(day * 60), 20));
			}
		}

		assertThat(countQueries(monday.minusYears(1))).isEqualTo(queriesForOnePitch);
	}

	// Gelir

	@Test
	@DisplayName("Uygulama geliri ödemeden, telefon geliri kayıtlı fiyattan gelir; toplam ikisinin toplamıdır (FR-60)")
	void sumsIncome() throws Exception {
		openEveryDay(pitch, LONG_AGO, 10, 0);
		// Rezervasyonların kayıtlı fiyatı 1500'dür; gelire ödenen tutar yazılır
		pay(testBusinesses.addBooking(pitch, slot(lastMonday, 20)), "1234.50");
		pay(testBusinesses.addBooking(pitch, slot(lastMonday, 21)), "1000");
		addPhoneBooking(pitch, slot(lastMonday, 22), "750.25");

		assertIncome(report(lastMonday, lastMonday), 2, "2234.50", 1, "750.25", "2984.75");
	}

	@Test
	@DisplayName("İadesi yapılmış ve reddedilmiş ödeme, iptal edilmiş telefon rezervasyonu gelire girmez (FR-60)")
	void ignoresUnearnedMoney() throws Exception {
		openEveryDay(pitch, LONG_AGO, 10, 0);
		Booking refunded = testBusinesses.addBooking(pitch, slot(lastMonday, 18));
		pay(refunded, "900");
		refund(refunded, "900");
		cancel(refunded);
		Booking declined = testBusinesses.addBooking(pitch, slot(lastMonday, 19));
		jdbc.update("""
				INSERT INTO payments (booking_id, request_id, amount, status, decline_reason)
				VALUES (?, ?, 900, 'DECLINED', 'CARD_DECLINED')""", declined.getId(), UUID.randomUUID());
		expire(declined);
		cancel(testBusinesses.addPhoneBooking(pitch, slot(lastMonday, 20)));

		assertIncome(report(lastMonday, lastMonday), 0, "0", 0, "0", "0");
	}

	@Test
	@DisplayName("Ödemesinden küçük iadede aradaki fark gelirde kalır (FR-60)")
	void keepsRestOfPartialRefund() throws Exception {
		openEveryDay(pitch, LONG_AGO, 10, 0);
		Booking refunded = testBusinesses.addBooking(pitch, slot(lastMonday, 18));
		pay(refunded, "900");
		refund(refunded, "600");
		cancel(refunded);
		pay(testBusinesses.addBooking(pitch, slot(lastMonday, 19)), "100");

		assertIncome(report(lastMonday, lastMonday), 1, "400", 0, "0", "400");
	}

	@Test
	@DisplayName("Oynanmakta olan maçın geliri sayılır, başlamamış maçınki sayılmaz (FR-60)")
	void countsOnlyStartedMatches() throws Exception {
		openEveryDay(pitch, LONG_AGO, 10, 0);
		pay(testBusinesses.addBooking(pitch, slot(monday, 12)), "100");
		pay(testBusinesses.addBooking(pitch, slot(monday, 13)), "1000");
		addPhoneBooking(pitch, slot(monday, 14), "5000");

		assertIncome(report(monday, monday), 1, "100", 0, "0", "100");
	}

	// Yardımcılar

	private Instant slot(LocalDate date, int hour) {
		return TurkeyTime.at(date, hour);
	}

	/** Sahanın bütün günlerinin, verilen tarihten başlayan saatlerini kaydeder. İki saat null ise saha kapalıdır. */
	private void openEveryDay(Pitch pitch, LocalDate validFrom, Integer openHour, Integer closeHour) {
		for (int day = 1; day <= 7; day++) {
			openDay(pitch, validFrom, day, openHour, closeHour);
		}
	}

	private void openDay(Pitch pitch, LocalDate validFrom, int dayOfWeek, Integer openHour, Integer closeHour) {
		jdbc.update("""
				INSERT INTO pitch_working_hours (pitch_id, day_of_week, open_hour, close_hour, valid_from)
				VALUES (?, ?, ?, ?, ?)""", pitch.getId(), dayOfWeek, openHour, closeHour, validFrom);
	}

	/**
	 * Geçen haftaya üç kesinleşmiş rezervasyon (pazartesi 20, çarşamba 01, pazar 23), dolu sayılmayacak üç kayıt ve
	 * üç kapatma yazar. Kapatmaların cuma 12:00'deki, 16-02 açık sahanın saatleri dışındadır.
	 */
	private void saveMixedWeek() {
		testBusinesses.addBooking(pitch, slot(lastMonday, 20));
		testBusinesses.addBooking(pitch, slot(lastMonday.plusDays(2), 1));
		testBusinesses.addPhoneBooking(pitch, slot(lastMonday.plusDays(6), 23));

		cancel(testBusinesses.addBooking(pitch, slot(lastMonday.plusDays(1), 20)));
		expire(testBusinesses.addBooking(pitch, slot(lastMonday.plusDays(1), 22)));
		testBusinesses.addHold(pitch, slot(lastMonday.plusDays(3), 20), clock.instant().plusSeconds(300));

		LocalDate friday = lastMonday.plusDays(4);
		testBusinesses.addClosure(pitch, slot(friday, 12));
		testBusinesses.addClosure(pitch, slot(friday, 18));
		testBusinesses.addClosure(pitch, slot(friday, 19));
	}

	/** Sahaya üç dönem çalışma saati; her saate de bazen rezervasyon veya kapatma yazar. */
	private void fillRandomly(Pitch pitch, LocalDate firstDay, Random random) {
		for (LocalDate validFrom : List.of(LONG_AGO, monday.minusDays(9), monday.minusDays(2))) {
			for (int day = 1; day <= 7; day++) {
				boolean closed = random.nextInt(6) == 0;
				openDay(pitch, validFrom, day, closed ? null : 12 + random.nextInt(8),
						closed ? null : random.nextInt(4));
			}
		}
		for (LocalDate day = firstDay; !day.isAfter(monday); day = day.plusDays(1)) {
			for (int hour = 0; hour < 24; hour++) {
				switch (random.nextInt(8)) {
					case 0 -> testBusinesses.addPhoneBooking(pitch, slot(day, hour));
					case 1 -> testBusinesses.addClosure(pitch, slot(day, hour));
					case 2 -> cancel(testBusinesses.addPhoneBooking(pitch, slot(day, hour)));
					default -> { }
				}
			}
		}
	}

	private Booking addPhoneBooking(Pitch pitch, Instant startsAt, String price) {
		Booking booking = testBusinesses.addPhoneBooking(pitch, startsAt);
		jdbc.update("UPDATE bookings SET price = ? WHERE id = ?", new BigDecimal(price), booking.getId());
		return booking;
	}

	private void cancel(Booking booking) {
		Long ownerId = business.getOwner().getId();
		jdbc.update("""
				UPDATE bookings SET status = 'CANCELLED', cancelled_at = now(), cancelled_by_user_id = ?,
					cancelled_by_name = 'Örnek Kişi', cancelled_by_role = 'OWNER', cancel_reason = 'Zemin bakımı'
				WHERE id = ?""", ownerId, booking.getId());
	}

	private void expire(Booking booking) {
		jdbc.update("UPDATE bookings SET status = 'EXPIRED' WHERE id = ?", booking.getId());
	}

	private void pay(Booking booking, String amount) {
		jdbc.update("INSERT INTO payments (booking_id, request_id, amount, status) VALUES (?, ?, ?, 'SUCCEEDED')",
				booking.getId(), UUID.randomUUID(), new BigDecimal(amount));
	}

	private void refund(Booking booking, String amount) {
		jdbc.update("INSERT INTO refunds (payment_id, amount) SELECT id, ? FROM payments WHERE booking_id = ?",
				new BigDecimal(amount), booking.getId());
	}

	private ResultActions report(LocalDate from, LocalDate to) throws Exception {
		return mvc.perform(get("/api/business/report?from=" + from + "&to=" + to)
				.header("Authorization", ownerLogin)).andExpect(status().isOk());
	}

	private ResultActions report(LocalDate from, LocalDate to, Pitch pitch) throws Exception {
		return mvc.perform(get("/api/business/report?from=" + from + "&to=" + to + "&pitchId=" + pitch.getId())
				.header("Authorization", ownerLogin)).andExpect(status().isOk());
	}

	private void assertHours(ResultActions report, int open, int booked, int closed, Integer percent)
			throws Exception {
		report.andExpect(content().json("""
				{"openHours": %d, "bookedHours": %d, "closedHours": %d, "occupancyPercent": %s}"""
				.formatted(open, booked, closed, percent)));
	}

	private void assertIncome(ResultActions report, int appBookings, String appIncome, int phoneBookings,
			String phoneIncome, String totalIncome) throws Exception {
		report.andExpect(content().json("""
				{"appBookings": %d, "appIncome": %s, "phoneBookings": %d, "phoneIncome": %s, "totalIncome": %s}"""
				.formatted(appBookings, appIncome, phoneBookings, phoneIncome, totalIncome)));
	}

	/** Saatin pazartesiden pazara yüzdeleri; raporda satırı yoksa yedi null. */
	private List<Integer> percentsOf(ResultActions report, int hour) throws Exception {
		List<Map<String, Object>> rows = JsonPath.read(bodyOf(report), "$.occupancy");
		Map<Integer, List<Integer>> percents = new TreeMap<>();
		for (Map<String, Object> row : rows) {
			percents.put((Integer) row.get("hour"), JsonPath.read(row, "$.percents"));
		}
		List<Integer> missingRow = new ArrayList<>();
		for (int day = 0; day < 7; day++) {
			missingRow.add(null);
		}
		return percents.getOrDefault(hour, missingRow);
	}

	private Integer percent(int booked, int open) {
		return open == 0 ? null : (int) Math.round(100.0 * booked / open);
	}

	private List<Map<String, Object>> startedSlots(Pitch pitch, LocalDate date) throws Exception {
		ResultActions calendar = mvc.perform(get("/api/pitches/" + pitch.getId() + "/calendar?date=" + date)
				.header("Authorization", ownerLogin)).andExpect(status().isOk());
		return JsonPath.read(bodyOf(calendar), "$.slots[?(@.started == true)]");
	}

	private String bodyOf(ResultActions response) throws Exception {
		return response.andReturn().getResponse().getContentAsString();
	}

	private long countQueries(LocalDate from) throws Exception {
		Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		statistics.clear();
		report(from, monday);
		return statistics.getPrepareStatementCount();
	}

}
