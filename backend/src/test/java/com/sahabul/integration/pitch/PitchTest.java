package com.sahabul.integration.pitch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.Review;
import com.sahabul.enums.BookingStatus;
import com.sahabul.exception.NotFoundException;
import com.sahabul.repository.BookingRepository;
import com.sahabul.repository.PitchRepository;
import com.sahabul.repository.ReviewRepository;
import com.sahabul.service.interfaces.IPitchScheduleService;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.Callable;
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
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class PitchTest {

	private static final String PITCH = """
			{"name": "B Sahası", "description": "Zemin yeni.", "covered": false, "playersPerSide": 8,
			 "hasShower": true, "hasParking": true}""";

	private static final String PRICES = """
			{"weekdayDay": 1000, "weekdayEvening": 1600.5, "weekendDay": 1300, "weekendEvening": 1900,
			 "eveningStartHour": 19}""";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

	@Autowired
	private PitchRepository pitchRepository;

	@Autowired
	private BookingRepository bookingRepository;

	@Autowired
	private ReviewRepository reviewRepository;

	@Autowired
	private IPitchScheduleService pitchScheduleService;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TransactionTemplate transactions;

	private Business business;

	private String authorization;

	/** Her test, hiç sahası olmayan onaylı bir işletmenin sahibiyle başlar. */
	@BeforeEach
	void saveOwner() {
		jdbc.execute("TRUNCATE users CASCADE");
		clock.reset();
		business = testBusinesses.create();
		authorization = testUsers.login(business.getOwner());
	}

	// Bilgiler

	@Test
	@DisplayName("Yeni saha yayında olmadan eklenir, kenardaki boşluklar atılır (FR-15)")
	void addsPitch() throws Exception {
		ResultActions response = add("""
				{"name": "  A Sahası ", "description": "   ", "covered": true, "playersPerSide": 7,
				 "hasShower": true, "hasParking": false}""");

		Long pitchId = pitchRepository.findAll().getFirst().getId();
		String pitch = """
				{
				  "id": %d,
				  "name": "A Sahası",
				  "description": null,
				  "covered": true,
				  "playersPerSide": 7,
				  "hasShower": true,
				  "hasParking": false,
				  "status": "UNPUBLISHED",
				  "hoursMissing": true,
				  "pricesMissing": true,
				  "prices": null,
				  "photoIds": [],
				  "averageRating": null,
				  "reviewCount": 0
				}
				""".formatted(pitchId);
		// STRICT: fazladan bir alan gelirse test başarısız olur
		response.andExpect(status().isCreated()).andExpect(content().json(pitch, JsonCompareMode.STRICT));
		detail(pitchId).andExpect(status().isOk()).andExpect(content().json(pitch, JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Sahanın bütün bilgileri değişir (FR-15)")
	void updatesPitch() throws Exception {
		Pitch pitch = testBusinesses.addPitch(business);

		update(pitch, PITCH).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("B Sahası"));

		ResultActions saved = detail(pitch.getId());
		saved.andExpect(jsonPath("$.name").value("B Sahası"));
		saved.andExpect(jsonPath("$.description").value("Zemin yeni."));
		saved.andExpect(jsonPath("$.covered").value(false));
		saved.andExpect(jsonPath("$.playersPerSide").value(8));
		saved.andExpect(jsonPath("$.hasShower").value(true));
		saved.andExpect(jsonPath("$.hasParking").value(true));
	}

	@Test
	@DisplayName("Hatalı alanların hepsi birlikte bildirilir ve hiçbir bilgi değişmez (FR-15)")
	void rejectsInvalidPitch() throws Exception {
		Pitch pitch = testBusinesses.addPitch(business);
		String invalid = """
				{"name": " ", "description": "%s", "covered": null, "playersPerSide": null,
				 "hasShower": true, "hasParking": true}""".formatted("a".repeat(1001));

		assertInvalidPitch(update(pitch, invalid));
		assertInvalidPitch(add(invalid));

		assertThat(pitchRepository.count()).isEqualTo(1);
		detail(pitch.getId()).andExpect(jsonPath("$.name").value("A Sahası"));
		detail(pitch.getId()).andExpect(jsonPath("$.hasShower").value(false));
	}

	@Test
	@DisplayName("100 karakterlik ad ve 1000 karakterlik açıklama kabul edilir (FR-15)")
	void acceptsLongestTexts() throws Exception {
		add(PITCH.replace("B Sahası", "a".repeat(100)).replace("Zemin yeni.", "a".repeat(1000)))
				.andExpect(status().isCreated());
	}

	@Test
	@DisplayName("101 karakterlik ad reddedilir (FR-15)")
	void rejectsLongName() throws Exception {
		assertFieldError(add(PITCH.replace("B Sahası", "a".repeat(101))), "name",
				"Saha adı en çok 100 karakter olabilir.");
	}

	@ParameterizedTest
	@ValueSource(ints = {5, 11})
	@DisplayName("5'e 5 ve 11'e 11 saha eklenebilir (FR-15)")
	void acceptsPlayersPerSide(int playersPerSide) throws Exception {
		add(PITCH.replace("8", "" + playersPerSide)).andExpect(status().isCreated())
				.andExpect(jsonPath("$.playersPerSide").value(playersPerSide));
	}

	@ParameterizedTest
	@ValueSource(ints = {4, 12})
	@DisplayName("4'e 4 ve 12'ye 12 saha eklenemez (FR-15)")
	void rejectsPlayersPerSide(int playersPerSide) throws Exception {
		assertFieldError(add(PITCH.replace("8", "" + playersPerSide)), "playersPerSide", "Kaça kaç oynandığını seç.");
	}

	@ParameterizedTest
	@ValueSource(strings = {"hasShower", "hasParking"})
	@DisplayName("Duş veya otopark bilgisi gönderilmezse istek okunamaz (FR-15)")
	void needsEveryKey(String key) throws Exception {
		add(PITCH.replace(key, "baska")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
	}

	// Fiyatlar

	@Test
	@DisplayName("Dört fiyat ve akşamın başlangıcı birlikte kaydedilir (FR-17)")
	void savesPrices() throws Exception {
		Pitch pitch = testBusinesses.addPitch(business);

		updatePrices(pitch, PRICES).andExpect(status().isOk()).andExpect(jsonPath("$.pricesMissing").value(false));

		ResultActions saved = detail(pitch.getId());
		saved.andExpect(jsonPath("$.pricesMissing").value(false));
		saved.andExpect(jsonPath("$.prices.weekdayDay").value(1000.0));
		saved.andExpect(jsonPath("$.prices.weekdayEvening").value(1600.5));
		saved.andExpect(jsonPath("$.prices.weekendDay").value(1300.0));
		saved.andExpect(jsonPath("$.prices.weekendEvening").value(1900.0));
		saved.andExpect(jsonPath("$.prices.eveningStartHour").value(19));
	}

	@Test
	@DisplayName("Hatalı fiyatların hepsi birlikte bildirilir ve hiçbir fiyat değişmez (FR-17)")
	void rejectsInvalidPrices() throws Exception {
		Pitch pitch = testBusinesses.addPublishedPitch(business);

		ResultActions response = updatePrices(pitch, """
				{"weekdayDay": 0, "weekdayEvening": -1, "weekendDay": 1.234, "weekendEvening": 123456789}""");

		response.andExpect(status().isBadRequest());
		response.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		response.andExpect(content().json("""
				{"fieldErrors": [
				  {"field": "weekdayDay", "message": "Fiyat 0'dan büyük olmalı."},
				  {"field": "weekdayEvening", "message": "Fiyat 0'dan büyük olmalı."},
				  {"field": "weekendDay", "message": "Geçerli bir fiyat yaz."},
				  {"field": "weekendEvening", "message": "Geçerli bir fiyat yaz."},
				  {"field": "eveningStartHour", "message": "Bir saat seç."}
				]}"""));
		detail(pitch.getId()).andExpect(jsonPath("$.prices.weekdayDay").value(900.0));
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 23})
	@DisplayName("Akşam 00:00 ile 23:00 arasında başlayabilir (FR-17)")
	void acceptsEveningStartHour(int hour) throws Exception {
		Pitch pitch = testBusinesses.addPitch(business);

		updatePrices(pitch, PRICES.replace("19}", hour + "}")).andExpect(status().isOk())
				.andExpect(jsonPath("$.prices.eveningStartHour").value(hour));
	}

	@ParameterizedTest
	@ValueSource(ints = {-1, 24})
	@DisplayName("Günün dışında kalan akşam saati reddedilir (FR-17)")
	void rejectsEveningStartHour(int hour) throws Exception {
		Pitch pitch = testBusinesses.addPitch(business);

		assertFieldError(updatePrices(pitch, PRICES.replace("19}", hour + "}")), "eveningStartHour", "Bir saat seç.");
	}

	@Test
	@DisplayName("Fiyat değişince yapılmış rezervasyonun ve ayrılmış saatin fiyatı aynı kalır (FR-19)")
	void keepsPriceOfBookings() throws Exception {
		Pitch pitch = testBusinesses.addPublishedPitch(business);
		Booking booking = testBusinesses.addBooking(pitch, hoursFromNow(2));
		Booking hold = testBusinesses.addHold(pitch, hoursFromNow(3), clock.instant().plusSeconds(300));

		updatePrices(pitch, PRICES).andExpect(status().isOk());

		assertThat(savedBooking(booking).getPrice()).isEqualByComparingTo("1500");
		assertThat(savedBooking(hold).getPrice()).isEqualByComparingTo("1500");
	}

	// Durum

	@Test
	@DisplayName("Yayına alınan sahada önce çalışma saati, sonra fiyat eksiği yazar; ikisi tamamlanınca saha yayındadır (FR-15, FR-17)")
	void showsWhatIsMissing() throws Exception {
		Pitch pitch = testBusinesses.addPitch(business);
		assertStatus(pitch, "UNPUBLISHED", true, true);

		publish(pitch).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("HOURS_MISSING"));
		assertStatus(pitch, "HOURS_MISSING", true, true);

		testBusinesses.addHours(pitch);
		assertStatus(pitch, "PRICES_MISSING", false, true);

		updatePrices(pitch, PRICES).andExpect(jsonPath("$.status").value("PUBLISHED"));
		assertStatus(pitch, "PUBLISHED", false, false);
	}

	@Test
	@DisplayName("Fiyatı tamam olsa da çalışma saati girilmemiş sahada saat eksiği yazar (FR-17)")
	void showsMissingHoursWithPrices() throws Exception {
		Pitch pitch = testBusinesses.addPitch(business);
		publish(pitch);
		updatePrices(pitch, PRICES);

		assertStatus(pitch, "HOURS_MISSING", true, false);
	}

	@ParameterizedTest
	@ValueSource(strings = {"weekday_day_price", "weekday_evening_price", "weekend_day_price", "weekend_evening_price",
			"evening_start_hour"})
	@DisplayName("Fiyatlardan biri veya akşamın başlangıcı eksikse fiyat eksiktir (FR-17)")
	void needsEveryPrice(String missingColumn) throws Exception {
		Pitch pitch = testBusinesses.addPublishedPitch(business);
		jdbc.update("UPDATE pitches SET " + missingColumn + " = NULL WHERE id = ?", pitch.getId());

		assertStatus(pitch, "PRICES_MISSING", false, true);
		detail(pitch.getId()).andExpect(jsonPath("$.prices").isEmpty());
	}

	// Liste

	@Test
	@DisplayName("Listede yalnız kendi işletmesinin sahaları, ekleniş sırasıyla ve durumlarıyla gelir (FR-15)")
	void listsPitches() throws Exception {
		Pitch first = testBusinesses.addPublishedPitch(business);
		Pitch second = testBusinesses.addPitch(business, "0 Sahası");
		testBusinesses.addPitch(testBusinesses.create());

		list().andExpect(status().isOk()).andExpect(content().json("""
				[
				  {"id": %d, "name": "A Sahası", "covered": true, "playersPerSide": 7, "status": "PUBLISHED",
				   "coverPhotoId": null, "averageRating": null, "reviewCount": 0},
				  {"id": %d, "name": "0 Sahası", "covered": true, "playersPerSide": 7, "status": "UNPUBLISHED",
				   "coverPhotoId": null, "averageRating": null, "reviewCount": 0}
				]
				""".formatted(first.getId(), second.getId()), JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Sahası olmayan işletmenin listesi boştur (FR-15)")
	void returnsEmptyList() throws Exception {
		testBusinesses.addPitch(testBusinesses.create());

		list().andExpect(status().isOk()).andExpect(content().json("[]", JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Liste, saha sayısı artınca daha çok sorgu yapmaz (FR-15)")
	void usesSameQueryCount() throws Exception {
		Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		testBusinesses.addPublishedPitch(business);
		testBusinesses.addPublishedPitch(business);
		statistics.clear();
		list().andExpect(jsonPath("$", hasSize(2)));
		long queriesForTwo = statistics.getPrepareStatementCount();

		for (int i = 0; i < 5; i++) {
			testBusinesses.addPublishedPitch(business);
		}
		statistics.clear();
		list().andExpect(jsonPath("$", hasSize(7)));

		assertThat(statistics.getPrepareStatementCount()).isEqualTo(queriesForTwo);
	}

	// Puan

	@Test
	@DisplayName("4,65 olan ortalama puan 4,7 gösterilir; kaldırılan yorum sayılmaz (FR-46)")
	void showsRating() throws Exception {
		Pitch pitch = testBusinesses.addPublishedPitch(business);
		// 13 x 5 + 7 x 4 = 93; 93 / 20 = 4,65
		addReviews(pitch, 5, 13);
		addReviews(pitch, 4, 7);
		Review removed = addReviews(pitch, 1, 1);
		removed.setRemovedAt(Instant.now());
		reviewRepository.save(removed);

		detail(pitch.getId()).andExpect(jsonPath("$.averageRating").value(4.7))
				.andExpect(jsonPath("$.reviewCount").value(20));
		list().andExpect(jsonPath("$[0].averageRating").value(4.7)).andExpect(jsonPath("$[0].reviewCount").value(20));
	}

	@Test
	@DisplayName("Her saha yalnız kendi yorumlarının ortalamasını gösterir (FR-46)")
	void separatesRatings() throws Exception {
		addReviews(testBusinesses.addPitch(business), 5, 2);
		addReviews(testBusinesses.addPitch(business), 3, 1);

		list().andExpect(jsonPath("$[*].averageRating", contains(5.0, 3.0)))
				.andExpect(jsonPath("$[*].reviewCount", contains(2, 1)));
	}

	// Yayın

	@Test
	@DisplayName("Rezervasyonu olmayan saha yayından kalkar ve yeniden yayına alınır (FR-15)")
	void unpublishesAndPublishes() throws Exception {
		Pitch pitch = testBusinesses.addPublishedPitch(business);

		unpublish(pitch).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UNPUBLISHED"));
		assertStatus(pitch, "UNPUBLISHED", false, false);

		publish(pitch).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PUBLISHED"));
		assertStatus(pitch, "PUBLISHED", false, false);
	}

	@Test
	@DisplayName("Aynı yayın işlemini yinelemek hata vermez ve bir şey değiştirmez (FR-15)")
	void repeatsPublication() throws Exception {
		Pitch pitch = testBusinesses.addPublishedPitch(business);

		publish(pitch).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PUBLISHED"));
		unpublish(pitch);
		unpublish(pitch).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UNPUBLISHED"));
	}

	@Test
	@DisplayName("Gelecek rezervasyonu veya ayrılmış saati olan saha yayından kalkmaz, çakışanlar saat sırasıyla listelenir (FR-21)")
	void listsConflicts() throws Exception {
		Pitch pitch = testBusinesses.addPublishedPitch(business);
		// Kayıt sırası saat sırasından bilerek farklıdır
		Booking phone = testBusinesses.addPhoneBooking(pitch, hoursFromNow(4));
		Booking app = testBusinesses.addBooking(pitch, hoursFromNow(3));
		Instant holdExpiresAt = clock.instant().plusSeconds(300).truncatedTo(ChronoUnit.SECONDS);
		Booking hold = testBusinesses.addHold(pitch, hoursFromNow(2), holdExpiresAt);

		ResultActions response = unpublish(pitch);

		response.andExpect(status().isConflict());
		response.andExpect(jsonPath("$.code").value("PITCH_HAS_BOOKINGS"));
		response.andExpect(jsonPath("$.detail").value("Sahada gelecek rezervasyon var."));
		response.andExpect(jsonPath("$.conflicts[*].bookingId",
				contains(hold.getId().intValue(), app.getId().intValue(), phone.getId().intValue())));
		response.andExpect(content().json("""
				{"conflicts": [
				  {"bookingId": %d, "status": "HELD", "source": "APP", "startsAt": "%s", "customerName": null,
				   "price": 1500, "holdExpiresAt": "%s"},
				  {"bookingId": %d, "status": "CONFIRMED", "source": "APP", "startsAt": "%s", "customerName": "%s",
				   "price": 1500, "holdExpiresAt": null},
				  {"bookingId": %d, "status": "CONFIRMED", "source": "PHONE", "startsAt": "%s",
				   "customerName": "Örnek Müşteri", "price": 1500, "holdExpiresAt": null}
				]}""".formatted(hold.getId(), hold.getStartsAt(), holdExpiresAt,
				app.getId(), app.getStartsAt(), app.getPlayer().getFullName(), phone.getId(), phone.getStartsAt())));
		response.andExpect(jsonPath("$.conflicts[0].length()").value(7));
		assertStatus(pitch, "PUBLISHED", false, false);
	}

	@Test
	@DisplayName("Başlamış maç, süresi dolmuş ayırma ve iptal edilmiş rezervasyon yayından kaldırmayı engellemez (FR-21)")
	void ignoresOtherBookings() throws Exception {
		Pitch pitch = testBusinesses.addPublishedPitch(business);
		testBusinesses.addBooking(pitch, hoursFromNow(0));
		Booking expiredHold = testBusinesses.addHold(pitch, hoursFromNow(2), clock.instant().minusSeconds(1));
		saveCancelled(testBusinesses.addBooking(pitch, hoursFromNow(3)));
		// Başka sahanın rezervasyonu bu sahayı ilgilendirmez
		testBusinesses.addBooking(testBusinesses.addPublishedPitch(business), hoursFromNow(4));

		unpublish(pitch).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UNPUBLISHED"));

		assertThat(savedBooking(expiredHold).getStatus()).isEqualTo(BookingStatus.EXPIRED);
	}

	@Test
	@DisplayName("Süresi dolmuş ayırma çakışanlar arasında listelenmez (FR-21)")
	void hidesExpiredHoldFromConflicts() throws Exception {
		Pitch pitch = testBusinesses.addPublishedPitch(business);
		testBusinesses.addHold(pitch, hoursFromNow(2), clock.instant().minusSeconds(1));
		Booking booking = testBusinesses.addBooking(pitch, hoursFromNow(3));

		unpublish(pitch).andExpect(status().isConflict())
				.andExpect(jsonPath("$.conflicts[*].bookingId", contains(booking.getId().intValue())));
	}

	// Takvim kilidi

	@Test
	@DisplayName("Kilit yalnız o sahanın süresi dolmuş ayırmasını kapatır (FR-21)")
	void expiresOnlyOwnHolds() {
		Pitch pitch = testBusinesses.addPublishedPitch(business);
		Pitch otherPitch = testBusinesses.addPublishedPitch(business);
		Instant now = clock.instant();
		Booking expired = testBusinesses.addHold(pitch, hoursFromNow(2), now.minusSeconds(1));
		Booking active = testBusinesses.addHold(pitch, hoursFromNow(3), now.plusSeconds(300));
		// Kesinleşen rezervasyonda ayırmanın bitiş zamanı geçmişte kalmış olabilir
		Booking confirmed = testBusinesses.addBooking(pitch, hoursFromNow(0));
		Booking other = testBusinesses.addHold(otherPitch, hoursFromNow(2), now.minusSeconds(1));

		transactions.executeWithoutResult(transaction -> pitchScheduleService.lock(pitch.getId()));

		assertThat(savedBooking(expired).getStatus()).isEqualTo(BookingStatus.EXPIRED);
		assertThat(savedBooking(active).getStatus()).isEqualTo(BookingStatus.HELD);
		assertThat(savedBooking(confirmed).getStatus()).isEqualTo(BookingStatus.CONFIRMED);
		assertThat(savedBooking(other).getStatus()).isEqualTo(BookingStatus.HELD);
	}

	@Test
	@DisplayName("Takvim kilidi açık bir transaction olmadan alınamaz (FR-21)")
	void needsTransaction() {
		Long pitchId = testBusinesses.addPitch(business).getId();

		assertThatThrownBy(() -> pitchScheduleService.lock(pitchId))
				.isInstanceOf(IllegalTransactionStateException.class);
		assertThatThrownBy(() -> pitchScheduleService.upcoming(pitchId))
				.isInstanceOf(IllegalTransactionStateException.class);
	}

	@Test
	@DisplayName("Olmayan sahanın takvimi kilitlenemez (FR-21)")
	void rejectsLockOfUnknownPitch() {
		assertThatThrownBy(
				() -> transactions.executeWithoutResult(transaction -> pitchScheduleService.lock(Long.MAX_VALUE)))
				.isInstanceOf(NotFoundException.class);
	}

	// Aynı anda gelen istekler

	@Test
	@DisplayName("Aynı anda kaydedilen fiyat, bilgi kaydı yüzünden kaybolmaz (FR-15, FR-17)")
	void infoKeepsSimultaneousPrice() throws Exception {
		Pitch pitch = testBusinesses.addPublishedPitch(business);

		sendDuring("UPDATE pitches SET weekday_day_price = 950 WHERE id = ?", pitch, () -> update(pitch, PITCH));

		detail(pitch.getId()).andExpect(jsonPath("$.name").value("B Sahası"))
				.andExpect(jsonPath("$.prices.weekdayDay").value(950.0));
	}

	@Test
	@DisplayName("Aynı anda kaydedilen bilgi, fiyat kaydı yüzünden kaybolmaz (FR-15, FR-17)")
	void pricesKeepSimultaneousInfo() throws Exception {
		Pitch pitch = testBusinesses.addPublishedPitch(business);

		sendDuring("UPDATE pitches SET name = 'Yeni Ad' WHERE id = ?", pitch, () -> updatePrices(pitch, PRICES));

		detail(pitch.getId()).andExpect(jsonPath("$.name").value("Yeni Ad"))
				.andExpect(jsonPath("$.prices.weekdayDay").value(1000.0));
	}

	@Test
	@DisplayName("Aynı anda kaydedilen bilgi, yayına alma yüzünden kaybolmaz (FR-15)")
	void publicationKeepsSimultaneousInfo() throws Exception {
		Pitch pitch = testBusinesses.addPitch(business);

		sendDuring("UPDATE pitches SET name = 'Yeni Ad' WHERE id = ?", pitch, () -> publish(pitch));

		detail(pitch.getId()).andExpect(jsonPath("$.name").value("Yeni Ad"))
				.andExpect(jsonPath("$.status").value("HOURS_MISSING"));
	}

	@Test
	@DisplayName("Yayından kaldırma, o sırada yapılan rezervasyonu da görür (FR-21)")
	void unpublicationSeesSimultaneousBooking() throws Exception {
		Pitch pitch = testBusinesses.addPublishedPitch(business);
		Booking booking = testBusinesses.addBooking(pitch, hoursFromNow(-1));

		// Rezervasyonun, kilit bırakılırken geleceğe alınması yeni rezervasyon yerine geçer
		ResultActions response = sendDuring("UPDATE bookings SET starts_at = starts_at + interval '3 hours' "
				+ "WHERE pitch_id = ?", pitch, () -> unpublish(pitch));

		response.andExpect(status().isConflict())
				.andExpect(jsonPath("$.conflicts[*].bookingId", contains(booking.getId().intValue())));
	}

	// Yardımcılar: istekler

	private ResultActions list() throws Exception {
		return mvc.perform(get("/api/business/pitches").header("Authorization", authorization));
	}

	private ResultActions detail(Long pitchId) throws Exception {
		return mvc.perform(get("/api/business/pitches/" + pitchId).header("Authorization", authorization));
	}

	private ResultActions add(String body) throws Exception {
		return mvc.perform(post("/api/business/pitches")
				.header("Authorization", authorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}

	private ResultActions update(Pitch pitch, String body) throws Exception {
		return mvc.perform(put("/api/business/pitches/" + pitch.getId())
				.header("Authorization", authorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}

	private ResultActions updatePrices(Pitch pitch, String body) throws Exception {
		return mvc.perform(put("/api/business/pitches/" + pitch.getId() + "/prices")
				.header("Authorization", authorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}

	private ResultActions publish(Pitch pitch) throws Exception {
		return mvc.perform(post("/api/business/pitches/" + pitch.getId() + "/publish")
				.header("Authorization", authorization));
	}

	private ResultActions unpublish(Pitch pitch) throws Exception {
		return mvc.perform(post("/api/business/pitches/" + pitch.getId() + "/unpublish")
				.header("Authorization", authorization));
	}

	/**
	 * Başka bir işlem sahayı kilitleyip değişiklik yaparken isteği gönderir. İstek kilidi bekler,
	 * değişiklik kaydedilince sürer.
	 */
	private ResultActions sendDuring(String change, Pitch pitch, Callable<ResultActions> request) throws Exception {
		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			Future<ResultActions> response = transactions.execute(transaction -> {
				jdbc.queryForList("SELECT id FROM pitches WHERE id = ? FOR UPDATE", pitch.getId());
				jdbc.update(change, pitch.getId());
				Future<ResultActions> waitingRequest = executor.submit(request);
				// Kilit yüzünden istek 1 saniyede bitemez
				assertThrows(TimeoutException.class, () -> waitingRequest.get(1, TimeUnit.SECONDS));
				return waitingRequest;
			});
			return response.get(10, TimeUnit.SECONDS);
		}
	}

	// Yardımcılar: kayıtlar

	/** Bulunduğumuz saatin başından bu kadar saat sonrası; 0 başlamış bir saattir. */
	private Instant hoursFromNow(int hours) {
		return clock.instant().truncatedTo(ChronoUnit.HOURS).plus(Duration.ofHours(hours));
	}

	private Booking savedBooking(Booking booking) {
		return bookingRepository.findById(booking.getId()).orElseThrow();
	}

	private void saveCancelled(Booking booking) {
		booking.setStatus(BookingStatus.CANCELLED);
		booking.setCancelledAt(Instant.now());
		booking.setCancelledByUser(booking.getPlayer());
		booking.setCancelledByName(booking.getPlayer().getFullName());
		booking.setCancelledByRole(booking.getPlayer().getRole());
		bookingRepository.save(booking);
	}

	/** Her biri ayrı bir geçmiş maça yazılan, aynı puanlı yorumlar kaydeder; sonuncusunu döndürür. */
	private Review addReviews(Pitch pitch, int rating, int count) {
		Review review = null;
		for (int i = 0; i < count; i++) {
			int hoursAgo = 1 + (int) bookingRepository.count();
			review = new Review();
			review.setBooking(testBusinesses.addBooking(pitch, hoursFromNow(-hoursAgo)));
			review.setRating(rating);
			review.setComment("Zemin çok iyi.");
			reviewRepository.save(review);
		}
		return review;
	}

	// Yardımcılar: kontroller

	private void assertStatus(Pitch pitch, String pitchStatus, boolean hoursMissing, boolean pricesMissing)
			throws Exception {
		detail(pitch.getId()).andExpect(jsonPath("$.status").value(pitchStatus))
				.andExpect(jsonPath("$.hoursMissing").value(hoursMissing))
				.andExpect(jsonPath("$.pricesMissing").value(pricesMissing));
		list().andExpect(jsonPath("$[0].status").value(pitchStatus));
	}

	private void assertInvalidPitch(ResultActions response) throws Exception {
		response.andExpect(status().isBadRequest());
		response.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		response.andExpect(jsonPath("$.fieldErrors", hasSize(4)));
		response.andExpect(content().json("""
				{"fieldErrors": [
				  {"field": "name", "message": "Saha adını yaz."},
				  {"field": "description", "message": "Açıklama en çok 1000 karakter olabilir."},
				  {"field": "covered", "message": "Saha türünü seç."},
				  {"field": "playersPerSide", "message": "Kaça kaç oynandığını seç."}
				]}"""));
	}

	private void assertFieldError(ResultActions response, String field, String message) throws Exception {
		response.andExpect(status().isBadRequest());
		response.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		response.andExpect(jsonPath("$.fieldErrors", hasSize(1)));
		response.andExpect(jsonPath("$.fieldErrors[0].field").value(field));
		response.andExpect(jsonPath("$.fieldErrors[0].message").value(message));
	}

}
