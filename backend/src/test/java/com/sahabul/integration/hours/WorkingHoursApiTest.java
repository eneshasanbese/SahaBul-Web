package com.sahabul.integration.hours;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.User;
import com.sahabul.enums.BookingStatus;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.BookingRepository;
import com.sahabul.repository.PitchWorkingHourRepository;
import com.sahabul.repository.UserRepository;
import com.sahabul.service.interfaces.IPitchHoursService;
import com.sahabul.service.schedule.PitchHours;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkeyTime;
import jakarta.persistence.EntityManagerFactory;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

/** Bir günün saatleri "16-2" gibi yazılır: 16:00'dan ertesi gün 02:00'ye kadar. Kapalı gün "kapalı"dır. */
@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class WorkingHoursApiTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private BookingRepository bookingRepository;

	@Autowired
	private PitchWorkingHourRepository pitchWorkingHourRepository;

	@Autowired
	private IPitchHoursService pitchHoursService;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TransactionTemplate transactions;

	private Business business;

	private Pitch pitch;

	private String owner;

	/** Testlerde "bugün"; hep pazartesidir. */
	private LocalDate monday;

	/** Her test, pazartesi öğlen, saati girilmemiş bir sahası olan onaylı işletmenin sahibiyle başlar. */
	@BeforeEach
	void savePitch() {
		jdbc.execute("TRUNCATE users CASCADE");
		monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		clock.set(TurkeyTime.at(monday, 12));
		business = testBusinesses.create();
		pitch = testBusinesses.addPitch(business);
		owner = testUsers.login(business.getOwner());
	}

	// Kaydetme

	@Test
	@DisplayName("Saati girilmemiş sahanın bugünkü ve ileri tarihli saatleri yoktur (FR-16)")
	void returnsNoHours() throws Exception {
		hours(owner).andExpect(status().isOk())
				.andExpect(content().json("""
						{"current": null, "upcoming": []}""", JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Tarihsiz kayıt bugün başlar; günler pazartesiden pazara döner (FR-16)")
	void savesFromToday() throws Exception {
		List<String> days = week("16-2", "kapalı", "10-0", "0-0", "6-6", "10-20", "9-23");
		// Gönderilen günlerin sırası önemsizdir
		Collections.reverse(days);

		String expected = """
				{
				  "current": [
				    {"dayOfWeek": 1, "openHour": 16, "closeHour": 2},
				    {"dayOfWeek": 2, "openHour": null, "closeHour": null},
				    {"dayOfWeek": 3, "openHour": 10, "closeHour": 0},
				    {"dayOfWeek": 4, "openHour": 0, "closeHour": 0},
				    {"dayOfWeek": 5, "openHour": 6, "closeHour": 6},
				    {"dayOfWeek": 6, "openHour": 10, "closeHour": 20},
				    {"dayOfWeek": 7, "openHour": 9, "closeHour": 23}
				  ],
				  "upcoming": []
				}
				""";
		save(owner, null, days).andExpect(status().isOk())
				.andExpect(content().json(expected, JsonCompareMode.STRICT));
		hours(owner).andExpect(content().json(expected, JsonCompareMode.STRICT));
		assertThat(rowCount(monday)).isEqualTo(7);
	}

	@Test
	@DisplayName("İleri tarihli değişiklikler bugünkü saatleri değiştirmez, tarih sırasıyla listelenir (FR-16)")
	void listsFutureChanges() throws Exception {
		save(owner, null, everyDay("10-0"));
		save(owner, monday.plusDays(20), everyDay("16-2"));

		save(owner, monday.plusDays(10), everyDay("12-0")).andExpect(status().isOk())
				.andExpect(jsonPath("$.current", hasSize(7)))
				.andExpect(jsonPath("$.current[0].openHour").value(10))
				.andExpect(jsonPath("$.upcoming[*].validFrom",
						contains(monday.plusDays(10).toString(), monday.plusDays(20).toString())))
				.andExpect(jsonPath("$.upcoming[0].days[*].dayOfWeek", contains(1, 2, 3, 4, 5, 6, 7)))
				.andExpect(jsonPath("$.upcoming[0].days[0].openHour").value(12))
				.andExpect(jsonPath("$.upcoming[1].days[0].openHour").value(16));
	}

	@Test
	@DisplayName("İleri tarihli değişiklik, günü gelince geçerli olur (FR-16)")
	void appliesChangeOnItsDay() throws Exception {
		save(owner, null, everyDay("10-0"));
		save(owner, monday.plusDays(3), everyDay("16-2"));

		clock.advance(Duration.ofDays(3));

		hours(owner).andExpect(jsonPath("$.current[0].openHour").value(16))
				.andExpect(jsonPath("$.upcoming", empty()));
	}

	@Test
	@DisplayName("İlk saatler ileri tarihliyse bugünkü saat yoktur, ama saha saati eksik sayılmaz (FR-16)")
	void acceptsFutureFirstHours() throws Exception {
		save(owner, monday.plusDays(5), everyDay("10-0")).andExpect(status().isOk())
				.andExpect(jsonPath("$.current").value((Object) null))
				.andExpect(jsonPath("$.upcoming", hasSize(1)));

		mvc.perform(get("/api/business/pitches/" + pitch.getId()).header("Authorization", owner))
				.andExpect(jsonPath("$.hoursMissing").value(false));
	}

	@Test
	@DisplayName("Aynı başlangıç tarihiyle yeniden kaydedilen saatler eskisinin yerine geçer (FR-16)")
	void updatesSameStartDate() throws Exception {
		LocalDate startDate = monday.plusDays(10);
		save(owner, startDate, everyDay("10-0"));

		save(owner, startDate, week("16-2", "16-2", "16-2", "16-2", "16-2", "16-2", "kapalı"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.upcoming", hasSize(1)))
				.andExpect(jsonPath("$.upcoming[0].days[0].openHour").value(16))
				.andExpect(jsonPath("$.upcoming[0].days[0].closeHour").value(2))
				.andExpect(jsonPath("$.upcoming[0].days[6].openHour").value((Object) null));
		assertThat(pitchWorkingHourRepository.count()).isEqualTo(7);
	}

	@Test
	@DisplayName("Yeni tarihle kaydedilen saatler, geçmiş ve ileri tarihli kayıtları değiştirmez (FR-16)")
	void keepsOtherStartDates() throws Exception {
		testBusinesses.addHours(pitch);
		save(owner, monday.plusDays(10), everyDay("12-0"));
		List<Map<String, Object>> oldRows = jdbc.queryForList("SELECT * FROM pitch_working_hours ORDER BY id");

		save(owner, null, everyDay("16-2")).andExpect(status().isOk());

		assertThat(jdbc.queryForList("SELECT * FROM pitch_working_hours WHERE valid_from <> ? ORDER BY id", monday))
				.hasSize(14).isEqualTo(oldRows);
		assertThat(rowCount(monday)).isEqualTo(7);
	}

	@Test
	@DisplayName("Başka sahanın saatleri değişmez ve görünmez (FR-16)")
	void separatesPitches() throws Exception {
		Pitch otherPitch = testBusinesses.addPitch(business);
		testBusinesses.addHours(otherPitch);

		hours(owner).andExpect(jsonPath("$.current").value((Object) null));
		save(owner, null, everyDay("16-2"));

		assertThat(jdbc.queryForList("SELECT DISTINCT open_hour FROM pitch_working_hours WHERE pitch_id = ?",
				Integer.class, otherPitch.getId())).containsExactly(10);
	}

	// Geçersiz saatler

	@Test
	@DisplayName("Eksik günlü hafta 400 alır ve kaydedilmez (FR-16)")
	void rejectsMissingDay() throws Exception {
		List<String> sixDays = everyDay("10-0").subList(0, 6);

		assertInvalidDays(save(owner, null, sixDays), "Bütün günlerin saatini gir veya günü kapalı işaretle.");
	}

	@Test
	@DisplayName("Tekrarlanan ve sekizinci gün 400 alır ve kaydedilmez (FR-16)")
	void rejectsExtraDay() throws Exception {
		List<String> repeatedDay = everyDay("10-0");
		repeatedDay.set(6, day(6, "10-0"));
		List<String> eightDays = everyDay("10-0");
		eightDays.add(day(7, "10-0"));

		assertInvalidDays(save(owner, null, repeatedDay), "Bütün günlerin saatini gir veya günü kapalı işaretle.");
		assertInvalidDays(save(owner, null, eightDays), "Bütün günlerin saatini gir veya günü kapalı işaretle.");
	}

	@Test
	@DisplayName("Yalnız açılışı dolu gün ve 24 değeri 400 alır ve kaydedilmez (FR-16)")
	void rejectsWrongHour() throws Exception {
		List<String> onlyOpening = everyDay("10-0");
		onlyOpening.set(2, """
				{"dayOfWeek": 3, "openHour": 10, "closeHour": null}""");

		assertInvalidDays(save(owner, null, onlyOpening), "Açılış ve kapanış saatini seç.");
		assertInvalidDays(save(owner, null, everyDay("10-24")), "Açılış ve kapanış saatini seç.");
	}

	@Test
	@DisplayName("Geçmiş başlangıç tarihi 422 alır ve kaydedilmez (FR-16)")
	void rejectsPastDate() throws Exception {
		save(owner, monday.minusDays(1), everyDay("10-0")).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("START_DATE_PAST"))
				.andExpect(jsonPath("$.fieldErrors", hasSize(1)))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("validFrom"))
				.andExpect(jsonPath("$.fieldErrors[0].message").value("Bugün veya sonraki bir gün seç."));
		assertThat(pitchWorkingHourRepository.count()).isZero();
	}

	@Test
	@DisplayName("Türkiye'de gece 01:00'de UTC'nin tarihi dün olsa da bugün, Türkiye'nin tarihidir (FR-16)")
	void usesTurkishDate() throws Exception {
		clock.set(TurkeyTime.at(monday, 1));

		save(owner, monday.minusDays(1), everyDay("10-0")).andExpect(status().isUnprocessableContent());
		save(owner, null, everyDay("10-0")).andExpect(status().isOk());

		assertThat(rowCount(monday)).isEqualTo(7);
	}

	@Test
	@DisplayName("Cuma kapanışı cumartesi açılışını geçerse hafta 422 alır ve kaydedilmez (FR-16)")
	void rejectsOverlap() throws Exception {
		assertOverlap(week("16-2", "16-2", "16-2", "16-2", "16-11", "10-2", "16-2"), 5);
	}

	@Test
	@DisplayName("Pazarın kapanışı pazartesinin açılışını geçerse hafta 422 alır ve kaydedilmez (FR-16)")
	void rejectsSundayOverlap() throws Exception {
		assertOverlap(week("1-20", "16-2", "16-2", "16-2", "16-2", "16-2", "16-2"), 7);
	}

	// Rezervasyonlarla çakışma

	@Test
	@DisplayName("Yeni saatlerin dışında kalan rezervasyon ve ayrılmış saat, saat sırasıyla listelenir (FR-21)")
	void listsConflicts() throws Exception {
		save(owner, null, everyDay("10-2"));
		Instant holdExpiresAt = clock.instant().plusSeconds(200);
		Booking hold = testBusinesses.addHold(pitch, slot(4, 11), holdExpiresAt);
		Booking noon = testBusinesses.addBooking(pitch, slot(3, 12));
		Booking night = testBusinesses.addPhoneBooking(pitch, slot(3, 1));
		// Yeni saatlerde de açık olan saat engel değildir
		testBusinesses.addBooking(pitch, slot(3, 17));

		save(owner, null, everyDay("16-0")).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PITCH_HAS_BOOKINGS"))
				.andExpect(jsonPath("$.conflicts[*].bookingId", contains(night.getId().intValue(),
						noon.getId().intValue(), hold.getId().intValue())))
				.andExpect(jsonPath("$.conflicts[0].customerName").value("Örnek Müşteri"))
				.andExpect(jsonPath("$.conflicts[2].status").value("HELD"));

		hours(owner).andExpect(jsonPath("$.current[0].openHour").value(10));
	}

	@Test
	@DisplayName("Kapatılan gündeki rezervasyon saat değişikliğini engeller (FR-21)")
	void closedDayConflicts() throws Exception {
		save(owner, null, everyDay("10-0"));
		Booking thursday = testBusinesses.addBooking(pitch, slot(3, 20));

		save(owner, null, week("10-0", "10-0", "10-0", "kapalı", "10-0", "10-0", "10-0"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.conflicts[*].bookingId", contains(thursday.getId().intValue())));
	}

	@Test
	@DisplayName("Süresi dolmuş ayırma ve başka sahanın rezervasyonu saat değişikliğini engellemez (FR-21)")
	void ignoresExpiredHoldAndOtherPitch() throws Exception {
		save(owner, null, everyDay("10-0"));
		Booking expiredHold = testBusinesses.addHold(pitch, slot(3, 12), clock.instant().minusSeconds(1));
		testBusinesses.addBooking(testBusinesses.addPitch(business), slot(3, 12));

		save(owner, null, everyDay("16-0")).andExpect(status().isOk());

		assertThat(bookingRepository.findById(expiredHold.getId()).orElseThrow().getStatus())
				.isEqualTo(BookingStatus.EXPIRED);
	}

	@Test
	@DisplayName("Başlangıç tarihinden önceki ve o günün eski gece saatindeki rezervasyon engel değildir (FR-21)")
	void ignoresBookingsOfOldHours() throws Exception {
		save(owner, null, everyDay("10-2"));
		// Çarşamba 05:00 eski saatlerin de dışındadır, ama değişiklik perşembe başlar
		testBusinesses.addBooking(pitch, slot(2, 5));
		// Perşembe 01:00, eski saatlerle çalışan çarşamba gününe aittir
		testBusinesses.addBooking(pitch, slot(3, 1));

		save(owner, monday.plusDays(3), everyDay("16-0")).andExpect(status().isOk());
	}

	@Test
	@DisplayName("Yeni açılış eski gece saatini kesiyorsa o saatteki rezervasyon engeldir (FR-16, FR-21)")
	void cutNightConflicts() throws Exception {
		save(owner, null, everyDay("10-2"));
		Booking night = testBusinesses.addBooking(pitch, slot(3, 1));

		save(owner, monday.plusDays(3), everyDay("0-1")).andExpect(status().isConflict())
				.andExpect(jsonPath("$.conflicts[*].bookingId", contains(night.getId().intValue())));
	}

	@Test
	@DisplayName("Sonraki değişikliğin zaten açık tuttuğu saatteki rezervasyon engel değildir (FR-16, FR-21)")
	void usesLaterChange() throws Exception {
		save(owner, null, everyDay("10-0"));
		save(owner, monday.plusDays(3), everyDay("9-0"));
		testBusinesses.addBooking(pitch, slot(5, 12));

		save(owner, null, everyDay("16-0")).andExpect(status().isOk());
	}

	// Aynı anda gelen işlemler

	@Test
	@DisplayName("Saat değişikliği, o sırada yapılan rezervasyonu da görür (FR-21)")
	void seesSimultaneousBooking() throws Exception {
		save(owner, null, everyDay("10-0"));
		Booking booking = testBusinesses.addBooking(pitch, slot(3, 17));

		// Rezervasyonun, kilit bırakılırken 12:00'ye alınması yeni rezervasyon yerine geçer
		ResultActions response = saveDuring("UPDATE bookings SET starts_at = starts_at - interval '5 hours' "
				+ "WHERE pitch_id = ?", everyDay("16-0"));

		response.andExpect(status().isConflict())
				.andExpect(jsonPath("$.conflicts[*].bookingId", contains(booking.getId().intValue())));
	}

	@Test
	@DisplayName("Saat değişikliği, o sırada kaydedilen başka saatleri de görür (FR-16, FR-21)")
	void seesSimultaneousHours() throws Exception {
		save(owner, null, everyDay("10-0"));
		save(owner, monday.plusDays(3), everyDay("9-0"));
		Booking booking = testBusinesses.addBooking(pitch, slot(5, 12));

		// Perşembeden başlayan değişiklik o sırada 16:00 açılışına çevrilir; cumartesi 12:00 artık kapalıdır
		ResultActions response = saveDuring("UPDATE pitch_working_hours SET open_hour = 16 "
				+ "WHERE open_hour = 9 AND pitch_id = ?", everyDay("16-0"));

		response.andExpect(status().isConflict())
				.andExpect(jsonPath("$.conflicts[*].bookingId", contains(booking.getId().intValue())));
	}

	@Test
	@DisplayName("Aynı anda gelen 8 kaydın hepsi başarılıdır, sahada o tarihe ait 7 satır kalır (FR-16)")
	void savesSimultaneously() throws Exception {
		try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
			List<Future<Integer>> responses = new ArrayList<>();
			for (int openHour = 8; openHour < 16; openHour++) {
				List<String> days = everyDay(openHour + "-0");
				responses.add(executor.submit(() -> save(owner, null, days).andReturn().getResponse().getStatus()));
			}
			for (Future<Integer> response : responses) {
				assertThat(response.get(30, TimeUnit.SECONDS)).isEqualTo(200);
			}
		}

		assertThat(rowCount(monday)).isEqualTo(7);
		// Yedi gün aynı kayıttan gelir, iki kayıt karışmaz
		assertThat(jdbc.queryForList("SELECT DISTINCT open_hour FROM pitch_working_hours", Integer.class)).hasSize(1);
	}

	// Yetki

	@Test
	@DisplayName("Çalışan saatleri görür ve kaydeder (FR-16)")
	void allowsEmployee() throws Exception {
		String employee = testUsers.login(testBusinesses.hire(business));

		save(employee, null, everyDay("16-2")).andExpect(status().isOk());
		hours(employee).andExpect(status().isOk()).andExpect(jsonPath("$.current[0].openHour").value(16));
	}

	@Test
	@DisplayName("Başka işletmenin sahibi ve çalışanı saatleri göremez ve değiştiremez (FR-10)")
	void rejectsOtherBusiness() throws Exception {
		Business otherBusiness = testBusinesses.create();

		assertForbidden(testUsers.login(otherBusiness.getOwner()), "ACCESS_DENIED");
		assertForbidden(testUsers.login(testBusinesses.hire(otherBusiness)), "ACCESS_DENIED");
	}

	@Test
	@DisplayName("Olmayan saha 404 alır (FR-16)")
	void rejectsUnknownPitch() throws Exception {
		jdbc.update("DELETE FROM pitches");

		hours(owner).andExpect(status().isNotFound());
		save(owner, null, everyDay("10-0")).andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("İşletmesi onaylanmamış sahip saat kaydedemez (FR-11)")
	void rejectsUnapprovedOwner() throws Exception {
		assertForbidden(testUsers.login(testBusinesses.create(BusinessStatus.PENDING).getOwner()),
				"BUSINESS_NOT_APPROVED");
	}

	@Test
	@DisplayName("Sahip askıdayken çalışan saatleri göremez ve değiştiremez (FR-70)")
	void rejectsEmployeeOfSuspendedOwner() throws Exception {
		String employee = testUsers.login(testBusinesses.hire(business));
		User suspendedOwner = business.getOwner();
		suspendedOwner.setSuspendedAt(Instant.now());
		userRepository.save(suspendedOwner);

		assertForbidden(employee, "OWNER_SUSPENDED");
	}

	@ParameterizedTest
	@EnumSource(value = UserRole.class, names = {"PLAYER", "ADMIN"})
	@DisplayName("Oyuncu ve yönetici çalışma saati adreslerini kullanamaz (FR-10)")
	void rejectsOtherRoles(UserRole role) throws Exception {
		assertForbidden(testUsers.login(testUsers.create(role)), "ACCESS_DENIED");
	}

	@Test
	@DisplayName("Giriş yapmamış kişi çalışma saati adreslerini kullanamaz (FR-10)")
	void needsLogin() throws Exception {
		hours("Bearer yok").andExpect(status().isUnauthorized());
		save("Bearer yok", null, everyDay("10-0")).andExpect(status().isUnauthorized());
	}

	// Toplu yükleme

	@Test
	@DisplayName("Bütün sahaların saatleri tek sorguyla okunur; saati olmayan saha boş gelir (FR-25)")
	void loadsPitchesWithOneQuery() {
		Pitch firstPitch = testBusinesses.addPitch(business);
		Pitch secondPitch = testBusinesses.addPitch(business);
		testBusinesses.addHours(firstPitch);
		testBusinesses.addHours(secondPitch);
		Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		statistics.clear();

		Map<Long, PitchHours> hours = pitchHoursService
				.load(List.of(pitch.getId(), firstPitch.getId(), secondPitch.getId()));

		assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
		assertThat(hours).hasSize(3);
		assertThat(hours.get(pitch.getId()).isEmpty()).isTrue();
		// 10:00-00:00 açık gün 14 saattir
		assertThat(hours.get(firstPitch.getId()).slots(monday)).hasSize(14);
		assertThat(hours.get(secondPitch.getId()).slots(monday)).hasSize(14);
	}

	// Yardımcılar: istekler

	private ResultActions hours(String authorization) throws Exception {
		return mvc.perform(get("/api/business/pitches/" + pitch.getId() + "/working-hours")
				.header("Authorization", authorization));
	}

	/** Tarih null ise değişiklik bugün başlar. */
	private ResultActions save(String authorization, LocalDate validFrom, List<String> days) throws Exception {
		String date = validFrom == null ? "null" : "\"" + validFrom + "\"";
		return mvc.perform(put("/api/business/pitches/" + pitch.getId() + "/working-hours")
				.header("Authorization", authorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"validFrom\": " + date + ", \"days\": [" + String.join(", ", days) + "]}"));
	}

	/**
	 * Başka bir işlem sahayı kilitleyip değişiklik yaparken bugünden başlayan saatleri gönderir. İstek kilidi
	 * bekler, değişiklik kaydedilince sürer.
	 */
	private ResultActions saveDuring(String change, List<String> days) throws Exception {
		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			Future<ResultActions> response = transactions.execute(transaction -> {
				jdbc.queryForList("SELECT id FROM pitches WHERE id = ? FOR UPDATE", pitch.getId());
				jdbc.update(change, pitch.getId());
				Future<ResultActions> waitingRequest = executor.submit(() -> save(owner, null, days));
				// Kilit yüzünden istek 1 saniyede bitemez
				assertThrows(TimeoutException.class, () -> waitingRequest.get(1, TimeUnit.SECONDS));
				return waitingRequest;
			});
			return response.get(10, TimeUnit.SECONDS);
		}
	}

	// Yardımcılar: saatler

	/** Pazartesiden pazara yedi günün JSON'u. */
	private List<String> week(String... hoursOfDays) {
		List<String> days = new ArrayList<>();
		for (int i = 0; i < hoursOfDays.length; i++) {
			days.add(day(i + 1, hoursOfDays[i]));
		}
		return days;
	}

	private List<String> everyDay(String hours) {
		return week(hours, hours, hours, hours, hours, hours, hours);
	}

	private String day(int dayOfWeek, String hours) {
		String openHour = hours.equals("kapalı") ? "null" : hours.split("-")[0];
		String closeHour = hours.equals("kapalı") ? "null" : hours.split("-")[1];
		return "{\"dayOfWeek\": %d, \"openHour\": %s, \"closeHour\": %s}".formatted(dayOfWeek, openHour, closeHour);
	}

	/** Pazartesiden bu kadar gün sonrasının verilen saati. */
	private Instant slot(int daysLater, int hour) {
		return TurkeyTime.at(monday.plusDays(daysLater), hour);
	}

	private int rowCount(LocalDate validFrom) {
		return jdbc.queryForObject("SELECT count(*) FROM pitch_working_hours WHERE pitch_id = ? AND valid_from = ?",
				Integer.class, pitch.getId(), validFrom);
	}

	// Yardımcılar: kontroller

	private void assertInvalidDays(ResultActions response, String message) throws Exception {
		response.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.fieldErrors", hasSize(1)))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("days"))
				.andExpect(jsonPath("$.fieldErrors[0].message").value(message));
		assertThat(pitchWorkingHourRepository.count()).isZero();
	}

	private void assertOverlap(List<String> days, int dayOfWeek) throws Exception {
		save(owner, null, days).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("HOURS_OVERLAP"))
				.andExpect(jsonPath("$.dayOfWeek").value(dayOfWeek));
		assertThat(pitchWorkingHourRepository.count()).isZero();
	}

	private void assertForbidden(String authorization, String code) throws Exception {
		hours(authorization).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(code));
		save(authorization, null, everyDay("10-0")).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value(code));
		assertThat(pitchWorkingHourRepository.count()).isZero();
	}

}
