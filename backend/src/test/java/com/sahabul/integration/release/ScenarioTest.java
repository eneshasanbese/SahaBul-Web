package com.sahabul.integration.release;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sahabul.enums.UserRole;
import com.sahabul.support.FakeMailService;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestPhotos;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkeyTime;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Altı iş akışı, baştan sona. Yönetici dışında her şey API ile oluşur; kodlar giden e-postadan okunur.
 * Kişilerin oturumu, isteğin Authorization başlığına yazılacak değer olarak tutulur.
 */
@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, FakeMailService.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class ScenarioTest {

	private static final String PASSWORD = "parola12";

	private static final String GOOD_CARD = "4111111111111111";

	private static final String POOR_CARD = "4000000000009995";

	private static final String OWNER_EMAIL = "sahip@example.com";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private FakeMailService mail;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private JdbcTemplate jdbc;

	private String admin;

	private LocalDate tuesday;

	/** Kaydolan her kişi farklı telefon alır. */
	private int lastPhone;

	/** Her senaryo pazartesi 12:00'de, yalnız yöneticinin olduğu boş uygulamada başlar. */
	@BeforeEach
	void start() {
		jdbc.execute("TRUNCATE users CASCADE");
		mail.reset();
		LocalDate monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		tuesday = monday.plusDays(1);
		clock.set(TurkeyTime.at(monday, 12));
		admin = testUsers.login(testUsers.create(UserRole.ADMIN));
		lastPhone = 0;
	}

	@Test
	@DisplayName("S1: Sahip reddedilen başvurusunu düzeltip onay alır, sahasını yayınlar ve saha aramada çıkar "
			+ "(FR-01, FR-02, FR-04, FR-11, FR-12, FR-15, FR-16, FR-17, FR-22, FR-58, FR-75)")
	void opensBusiness() throws Exception {
		String owner = signUp("OWNER", "Örnek Sahip", OWNER_EMAIL);

		// Başvurur, yönetici reddeder; onaylanmadan saha ekleyemez
		apply(owner, "Işık Halı Saha", "Eksik adres").andExpect(status().isOk());
		call("GET", "/api/admin/businesses/pending-count", admin, null).andExpect(jsonPath("$.count").value(1));
		long businessId = findBusiness("PENDING");
		call("POST", "/api/admin/businesses/" + businessId + "/reject", admin, """
				{"reason": "Açık adres eksik."}""").andExpect(status().isNoContent());
		call("GET", "/api/business", owner, null).andExpect(jsonPath("$.status").value("REJECTED"))
				.andExpect(jsonPath("$.rejectionReason").value("Açık adres eksik."));
		assertNotifications(owner, "APPLICATION_DECIDED");
		addPitch(owner).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("BUSINESS_NOT_APPROVED"));

		// Düzeltip yeniden gönderir, yönetici onaylar
		apply(owner, "Işık Halı Saha", "Örnek Mah. 1. Sok. No: 1").andExpect(jsonPath("$.status").value("PENDING"));
		call("POST", "/api/admin/businesses/" + businessId + "/approve", admin, null).andExpect(status().isNoContent());
		call("GET", "/api/admin/businesses/pending-count", admin, null).andExpect(jsonPath("$.count").value(0));
		assertThat(findBusiness("APPROVED")).isEqualTo(businessId);
		assertNotifications(owner, "APPLICATION_DECIDED", "APPLICATION_DECIDED");

		// Sahayı ekler; yayına alınmadan aramada çıkmaz
		long pitchId = idOf(addPitch(owner).andExpect(status().isCreated()));
		ResultActions photos = mvc.perform(multipart("/api/business/pitches/" + pitchId + "/photos")
				.file(new MockMultipartFile("file", "saha.jpg", "image/jpeg", TestPhotos.jpeg(200, 100)))
				.header("Authorization", owner)).andExpect(status().isCreated());
		Integer photoId = read(photos, "$[0]");
		saveHours(owner, pitchId).andExpect(status().isOk());
		savePrices(owner, pitchId).andExpect(status().isOk());
		searchPitch("ışık").andExpect(jsonPath("$.items", empty()));
		call("POST", "/api/business/pitches/" + pitchId + "/publish", owner, null).andExpect(status().isOk());

		// Girişsiz kişi sahayı adıyla bulur, fiyatını, fotoğrafını ve boş saatini görür
		searchPitch("ışık").andExpect(jsonPath("$.items", hasSize(1)))
				.andExpect(jsonPath("$.items[0].id").value(pitchId))
				.andExpect(jsonPath("$.items[0].coverPhotoId").value(photoId))
				.andExpect(jsonPath("$.items[0].lowestPrice").value(900));
		call("GET", "/api/photos/" + photoId, null, null).andExpect(status().isOk());
		assertSlot(pitchId, tuesday, 20, true);
	}

	@Test
	@DisplayName("S2: Oyuncu ikinci kartıyla öder, maçtan sonra yorum yazar; puan sahada, gelir raporda görünür "
			+ "(FR-24, FR-25, FR-26, FR-27, FR-28, FR-32, FR-33, FR-34, FR-35, FR-36, FR-37, FR-45, FR-46, FR-47, "
			+ "FR-58, FR-59, FR-60)")
	void playsMatch() throws Exception {
		String owner = openBusiness();
		long pitchId = openPitch(owner);
		String player = signUp("PLAYER", "Birinci Oyuncu", "oyuncu1@example.com");
		String otherPlayer = signUp("PLAYER", "İkinci Oyuncu", "oyuncu2@example.com");

		call("PUT", "/api/favorites/" + pitchId, player, null).andExpect(status().isNoContent());
		call("GET", "/api/favorites", player, null).andExpect(jsonPath("$.items[*].id", contains((int) pitchId)));

		// Saat ayrılınca başkası alamaz; ilk kart reddedilir, ikincisiyle ödenir
		long bookingId = idOf(hold(player, pitchId, slot(20)).andExpect(status().isCreated()));
		assertSlot(pitchId, tuesday, 20, false);
		hold(otherPlayer, pitchId, slot(20)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("SLOT_TAKEN"));
		UUID poorCardRequest = UUID.randomUUID();
		pay(player, bookingId, poorCardRequest, POOR_CARD).andExpect(jsonPath("$.status").value("DECLINED"))
				.andExpect(jsonPath("$.declineReason").value("INSUFFICIENT_FUNDS"));
		UUID goodCardRequest = UUID.randomUUID();
		pay(player, bookingId, goodCardRequest, GOOD_CARD).andExpect(jsonPath("$.status").value("SUCCEEDED"));
		// Aynı istek ikinci kez ulaşırsa yeni ödeme alınmaz; bunu rapordaki gelir de gösterir
		pay(player, bookingId, goodCardRequest, GOOD_CARD).andExpect(jsonPath("$.status").value("SUCCEEDED"));
		hold(otherPlayer, pitchId, slot(20)).andExpect(jsonPath("$.code").value("SLOT_TAKEN"));
		assertNotifications(player, "BOOKING_CONFIRMED");
		assertNotifications(owner, "NEW_BOOKING", "APPLICATION_DECIDED");

		// Maç bitmeden yorum yazılamaz
		review(player, bookingId, 4).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("REVIEW_NOT_ALLOWED"));
		clock.set(slot(21));
		long reviewId = idOf(review(player, bookingId, 4).andExpect(status().isCreated()), "$.review.id");
		call("POST", "/api/reviews/" + reviewId + "/replies", owner, """
				{"text": "Yine bekleriz."}""").andExpect(status().isCreated());
		assertNotifications(player, "REVIEW_REPLIED", "BOOKING_CONFIRMED");
		assertNotifications(owner, "NEW_REVIEW", "NEW_BOOKING", "APPLICATION_DECIDED");

		call("GET", "/api/pitches/" + pitchId, null, null).andExpect(jsonPath("$.averageRating").value(4.0))
				.andExpect(jsonPath("$.reviewCount").value(1))
				.andExpect(jsonPath("$.latestReviews[0].comment").value("Zemin iyiydi."))
				.andExpect(jsonPath("$.latestReviews[0].replies[0].text").value("Yine bekleriz."))
				.andExpect(jsonPath("$.latestReviews[0].replies[0].businessReply").value(true));

		// Salı 00, 01 ve 16-21 saatleri açık ve başlamıştır, biri doludur
		call("GET", "/api/business/report?from=" + tuesday + "&to=" + tuesday, owner, null)
				.andExpect(jsonPath("$.openHours").value(8))
				.andExpect(jsonPath("$.bookedHours").value(1))
				.andExpect(jsonPath("$.appBookings").value(1))
				.andExpect(jsonPath("$.appIncome").value(1500))
				.andExpect(jsonPath("$.totalIncome").value(1500))
				.andExpect(jsonPath("$.occupancy[?(@.hour == 20)].percents[1]", contains(100)));
	}

	@Test
	@DisplayName("S3: İptal edilen saati başkası alır; sahip onu iptal edince ilan kapanır, istek atana haber gider "
			+ "(FR-41, FR-42, FR-43, FR-44, FR-48, FR-51, FR-55, FR-58)")
	void cancelsBookings() throws Exception {
		String owner = openBusiness();
		long pitchId = openPitch(owner);
		String firstPlayer = signUp("PLAYER", "Birinci Oyuncu", "oyuncu1@example.com");
		String secondPlayer = signUp("PLAYER", "İkinci Oyuncu", "oyuncu2@example.com");
		String requester = signUp("PLAYER", "Üçüncü Oyuncu", "oyuncu3@example.com");

		// Oyuncu iptal eder, iadesini görür, saat boşalır
		long firstBooking = book(firstPlayer, pitchId, slot(20));
		call("POST", "/api/bookings/" + firstBooking + "/cancel", firstPlayer, null).andExpect(status().isOk());
		call("GET", "/api/bookings/" + firstBooking, firstPlayer, null)
				.andExpect(jsonPath("$.status").value("CANCELLED"))
				.andExpect(jsonPath("$.refund.amount").value(1500))
				.andExpect(jsonPath("$.refund.refundedAt").isNotEmpty());
		assertSlot(pitchId, tuesday, 20, true);

		// Boşalan saati başkası alır ve ilan açar
		long secondBooking = book(secondPlayer, pitchId, slot(20));
		ResultActions ad = openAd(secondPlayer, secondBooking).andExpect(status().isCreated());
		long adId = idOf(ad);
		sendRequest(requester, adId, idOf(ad, "$.positions[0].id")).andExpect(status().isCreated());

		// Sahip gerekçeyle iptal eder; ilan kapanır, cevaplanmamış istek düşer
		call("POST", "/api/bookings/" + secondBooking + "/staff-cancel", owner, """
				{"reason": "Zemin bakımı"}""").andExpect(status().isOk());
		call("GET", "/api/bookings/" + secondBooking, secondPlayer, null)
				.andExpect(jsonPath("$.cancellation.reason").value("Zemin bakımı"))
				.andExpect(jsonPath("$.cancellation.role").value("OWNER"))
				.andExpect(jsonPath("$.refund.amount").value(1500));
		call("GET", "/api/ads/" + adId, secondPlayer, null).andExpect(jsonPath("$.status").value("CLOSED"))
				.andExpect(jsonPath("$.closeReason").value("BOOKING_CANCELLED"));
		call("GET", "/api/join-requests", requester, null).andExpect(jsonPath("$.items[0].status").value("DROPPED"));
		assertNotifications(requester, "AD_CANCELLED");
		call("GET", "/api/notifications", secondPlayer, null)
				.andExpect(jsonPath("$.items[*].type", hasItem("BOOKING_CANCELLED")));
		assertSlot(pitchId, tuesday, 20, true);
	}

	@Test
	@DisplayName("S4: Telefonlar yalnız katılım sürerken görünür; oyuncu vazgeçer, başka oyuncu çıkarılır "
			+ "(FR-48, FR-49, FR-50, FR-51, FR-52, FR-53, FR-54, FR-72, FR-73)")
	void findsPlayer() throws Exception {
		long pitchId = openPitch(openBusiness());
		String adOwner = signUp("PLAYER", "İlan Sahibi", "ilan@example.com");
		String adOwnerPhone = phoneOf(adOwner);
		String firstPlayer = signUp("PLAYER", "Birinci Oyuncu", "oyuncu1@example.com");
		String secondPlayer = signUp("PLAYER", "İkinci Oyuncu", "oyuncu2@example.com");
		ResultActions ad = openAd(adOwner, book(adOwner, pitchId, slot(20))).andExpect(status().isCreated());
		long adId = idOf(ad);
		long positionId = idOf(ad, "$.positions[0].id");

		// Oyuncu ilanı arayıp istek gönderir; kabul edilene kadar telefon görünmez
		call("GET", "/api/ads?position=FORWARD", firstPlayer, null)
				.andExpect(jsonPath("$.items[*].id", contains((int) adId)));
		long firstRequest = idOf(sendRequest(firstPlayer, adId, positionId)
				.andExpect(jsonPath("$.myRequest.ownerPhone").isEmpty()), "$.myRequest.id");
		assertNoPhone(adOwner, adId, phoneOf(firstPlayer));

		// Kabul edilince ilan dolar, iki taraf birbirinin telefonunu görür, üçüncü kişi görmez
		answer(adOwner, firstRequest, "accept").andExpect(jsonPath("$.status").value("FULL"))
				.andExpect(jsonPath("$.participants[0].phone").value(phoneOf(firstPlayer)));
		call("GET", "/api/ads/" + adId, firstPlayer, null)
				.andExpect(jsonPath("$.myRequest.ownerPhone").value(adOwnerPhone));
		assertNoPhone(secondPlayer, adId, adOwnerPhone);
		assertNoPhone(secondPlayer, adId, phoneOf(firstPlayer));

		// Oyuncu vazgeçince numaralar gizlenir, ilan yeniden açılır
		answer(firstPlayer, firstRequest, "leave").andExpect(status().isOk());
		assertNoPhone(firstPlayer, adId, adOwnerPhone);
		assertNoPhone(adOwner, adId, phoneOf(firstPlayer));
		call("GET", "/api/ads/mine", adOwner, null).andExpect(jsonPath("$.items[0].status").value("OPEN"));

		// Başka oyuncu kabul edilir, sonra çıkarılır; aynı ilana yeniden istek gönderemez
		long secondRequest = idOf(sendRequest(secondPlayer, adId, positionId), "$.myRequest.id");
		answer(adOwner, secondRequest, "accept").andExpect(status().isOk());
		call("GET", "/api/ads/" + adId, secondPlayer, null)
				.andExpect(jsonPath("$.myRequest.ownerPhone").value(adOwnerPhone));
		answer(adOwner, secondRequest, "remove").andExpect(jsonPath("$.participants", empty()));
		assertNoPhone(secondPlayer, adId, adOwnerPhone);
		assertNoPhone(adOwner, adId, phoneOf(secondPlayer));
		sendRequest(secondPlayer, adId, positionId).andExpect(jsonPath("$.code").value("ALREADY_REQUESTED"));

		call("GET", "/api/join-requests", firstPlayer, null).andExpect(jsonPath("$.items[0].status").value("LEFT"));
		call("GET", "/api/join-requests", secondPlayer, null)
				.andExpect(jsonPath("$.items[0].status").value("REMOVED"));
	}

	@Test
	@DisplayName("S5: Davetle gelen iki çalışan takvimi yönetir; çıkarılınca biri oyuncuya döner, öbürü giremez "
			+ "(FR-13, FR-14, FR-18, FR-20, FR-30, FR-66, FR-67)")
	void managesStaff() throws Exception {
		String owner = openBusiness();
		long pitchId = openPitch(owner);
		String player = signUp("PLAYER", "Eski Oyuncu", "oyuncu@example.com");
		call("POST", "/api/business/invitations", owner, """
				{"wantedCount": 2, "people": [{"fullName": "Eski Oyuncu", "email": "oyuncu@example.com"},
				 {"fullName": "Yeni Kişi", "email": "yeni@example.com"}]}""").andExpect(status().isCreated());

		// Oyuncu kabul edince oturumu kapanır, çalışan olarak girer
		call("POST", "/api/invitations/accept-as-player", player, """
				{"code": "%s"}""".formatted(mail.lastCodeFor("oyuncu@example.com"))).andExpect(status().isNoContent());
		call("GET", "/api/account", player, null).andExpect(status().isUnauthorized());
		String firstEmployee = loginOf(login("oyuncu@example.com")
				.andExpect(jsonPath("$.account.role").value("EMPLOYEE")));

		// Hesabı olmayan kişi telefonunu ve parolasını yazarak kabul eder
		String code = mail.lastCodeFor("yeni@example.com");
		call("POST", "/api/invitations/verify", null, """
				{"email": "yeni@example.com", "code": "%s"}""".formatted(code))
				.andExpect(jsonPath("$.nextStep").value("REGISTER"));
		String secondEmployee = loginOf(call("POST", "/api/invitations/accept", null, """
				{"email": "yeni@example.com", "code": "%s", "phone": "%s", "password": "%s"}"""
				.formatted(code, nextPhone(), PASSWORD)).andExpect(status().isOk()));

		// Biri telefon rezervasyonu girer, öbürü saat kapatır. Cumartesi 00:00, cuma akşamı fiyatıyladır
		LocalDate saturday = tuesday.plusDays(4);
		addPhoneBooking(firstEmployee, pitchId, TurkeyTime.at(saturday, 0)).andExpect(status().isCreated());
		call("POST", "/api/business/pitches/" + pitchId + "/closures", secondEmployee, """
				{"startsAt": "%s", "hourCount": 2}""".formatted(TurkeyTime.at(saturday, 18)))
				.andExpect(status().isNoContent());
		call("GET", "/api/pitches/" + pitchId + "/calendar?date=" + saturday, owner, null)
				.andExpect(jsonPath("$.slots[?(@.type == 'PHONE')].startsAt",
						contains(TurkeyTime.at(saturday, 0).toString())))
				.andExpect(jsonPath("$.slots[?(@.type == 'PHONE')].price", contains(1500.0)))
				.andExpect(jsonPath("$.slots[?(@.type == 'CLOSED')].closedByName", contains("Yeni Kişi", "Yeni Kişi")));
		for (String employee : List.of(firstEmployee, secondEmployee)) {
			savePrices(employee, pitchId).andExpect(status().isForbidden());
		}

		// Sahip ikisini de çıkarır, oturumları kapanır
		List<Integer> employeeIds = read(call("GET", "/api/business/staff", owner, null), "$.employees[*].id");
		assertThat(employeeIds).hasSize(2);
		for (Integer employeeId : employeeIds) {
			call("POST", "/api/business/employees/" + employeeId + "/remove", owner, null).andExpect(status().isOk());
		}
		for (String employee : List.of(firstEmployee, secondEmployee)) {
			call("GET", "/api/business/calendar", employee, null).andExpect(status().isUnauthorized());
		}
		login("oyuncu@example.com").andExpect(status().isOk()).andExpect(jsonPath("$.account.role").value("PLAYER"));
		login("yeni@example.com").andExpect(jsonPath("$.code").value("ACCOUNT_PASSIVE"));
	}

	@Test
	@DisplayName("S6: Şikâyet edilen yorum kalkar; askıdaki oyuncunun ilanı kapanır, askıdaki sahibin sahası gizlenir "
			+ "(FR-61, FR-62, FR-63, FR-70, FR-71)")
	void moderates() throws Exception {
		String owner = openBusiness();
		long pitchId = openPitch(owner);
		String employee = hire(owner, "calisan@example.com");
		String goodPlayer = signUp("PLAYER", "İyi Oyuncu", "iyi@example.com");
		String badPlayer = signUp("PLAYER", "Kötü Oyuncu", "kotu@example.com");
		long goodMatch = book(goodPlayer, pitchId, slot(20));
		long badMatch = book(badPlayer, pitchId, slot(21));
		clock.set(slot(22));
		review(goodPlayer, goodMatch, 5).andExpect(status().isCreated());
		long badReview = idOf(review(badPlayer, badMatch, 1).andExpect(status().isCreated()), "$.review.id");
		assertRating(pitchId, 3.0);

		// Çalışan yorumu şikâyet eder, yönetici kaldırır; puan değişir
		call("POST", "/api/reviews/" + badReview + "/complaints", employee, """
				{"reason": "INSULT"}""").andExpect(status().isNoContent());
		call("GET", "/api/admin/complaints/pending-count", admin, null).andExpect(jsonPath("$.count").value(1));
		long complaintId = idOf(call("GET", "/api/admin/complaints?status=PENDING", admin, null), "$.items[0].id");
		call("POST", "/api/admin/complaints/" + complaintId + "/remove-content", admin, null)
				.andExpect(status().isOk());
		assertRating(pitchId, 5.0);

		// Oyuncu askıya alınır: oturumu ve ilanı kapanır, ilanına gelen istek düşer
		Instant thursdayMatch = TurkeyTime.at(tuesday.plusDays(2), 20);
		ResultActions ad = openAd(badPlayer, book(badPlayer, pitchId, thursdayMatch));
		sendRequest(goodPlayer, idOf(ad), idOf(ad, "$.positions[0].id")).andExpect(status().isCreated());
		setSuspended("kotu@example.com", "suspend");
		call("GET", "/api/account", badPlayer, null).andExpect(status().isUnauthorized());
		login("kotu@example.com").andExpect(jsonPath("$.code").value("ACCOUNT_SUSPENDED"));
		call("GET", "/api/ads", goodPlayer, null).andExpect(jsonPath("$.items", empty()));
		call("GET", "/api/join-requests", goodPlayer, null).andExpect(jsonPath("$.items[0].status").value("DROPPED"));

		// Sahip askıya alınır: saha gizlenir; çalışan takvimi görür ve iptal eder, rezervasyon giremez
		setSuspended(OWNER_EMAIL, "suspend");
		call("GET", "/api/pitches/" + pitchId, null, null).andExpect(status().isNotFound());
		searchPitch("Örnek").andExpect(jsonPath("$.items", empty()));
		call("GET", "/api/business/calendar", employee, null).andExpect(jsonPath("$.ownerSuspended").value(true));
		ResultActions day = call("GET", "/api/pitches/" + pitchId + "/calendar?date=" + tuesday.plusDays(2), employee,
				null).andExpect(status().isOk());
		List<Integer> bookingIds = read(day, "$.slots[?(@.type == 'APP')].bookingId");
		assertThat(bookingIds).hasSize(1);
		addPhoneBooking(employee, pitchId, TurkeyTime.at(tuesday.plusDays(2), 18)).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("OWNER_SUSPENDED"));
		call("POST", "/api/bookings/" + bookingIds.getFirst() + "/staff-cancel", employee, """
				{"reason": "Saha kapalı"}""").andExpect(status().isOk());

		// İkisi de yeniden açılır; saha geri gelir, oyuncunun eski oturumu yine geçmez
		setSuspended(OWNER_EMAIL, "reactivate");
		setSuspended("kotu@example.com", "reactivate");
		assertRating(pitchId, 5.0);
		addPhoneBooking(employee, pitchId, TurkeyTime.at(tuesday.plusDays(2), 18)).andExpect(status().isCreated());
		call("GET", "/api/account", badPlayer, null).andExpect(status().isUnauthorized());
		login("kotu@example.com").andExpect(status().isOk());
	}

	// Hesap

	/** Kaydolur, e-postadaki kodu girer; açılan oturumu döndürür. */
	private String signUp(String role, String fullName, String email) throws Exception {
		call("POST", "/api/auth/register", null, """
				{"role": "%s", "fullName": "%s", "email": "%s", "phone": "%s", "password": "%s"}"""
				.formatted(role, fullName, email, nextPhone(), PASSWORD)).andExpect(status().isOk());
		return loginOf(call("POST", "/api/auth/register/verify", null, """
				{"email": "%s", "code": "%s", "password": "%s"}"""
				.formatted(email, mail.lastCodeFor(email), PASSWORD)).andExpect(status().isOk()));
	}

	private ResultActions login(String email) throws Exception {
		return call("POST", "/api/auth/login", null, """
				{"email": "%s", "password": "%s"}""".formatted(email, PASSWORD));
	}

	private String loginOf(ResultActions session) throws Exception {
		String token = read(session, "$.token");
		return "Bearer " + token;
	}

	private String nextPhone() {
		lastPhone++;
		return "+90555000000" + lastPhone;
	}

	private String phoneOf(String login) throws Exception {
		return read(call("GET", "/api/account", login, null), "$.phone");
	}

	/** Yönetici kullanıcıyı e-postasıyla bulur; action "suspend" veya "reactivate"dir. */
	private void setSuspended(String email, String action) throws Exception {
		long userId = idOf(call("GET", "/api/admin/users?search=" + email, admin, null), "$.items[0].id");
		call("POST", "/api/admin/users/" + userId + "/" + action, admin, null).andExpect(status().isOk());
	}

	// İşletme

	/** Yeni sahip kaydolur, "Örnek Halı Saha" ile başvurur, yönetici onaylar; sahibin oturumu döner. */
	private String openBusiness() throws Exception {
		String owner = signUp("OWNER", "Örnek Sahip", OWNER_EMAIL);
		apply(owner, "Örnek Halı Saha", "Örnek Mah. 1. Sok. No: 1").andExpect(status().isOk());
		call("POST", "/api/admin/businesses/" + findBusiness("PENDING") + "/approve", admin, null)
				.andExpect(status().isNoContent());
		return owner;
	}

	/** Her gün 16:00-02:00 açık, akşamı 1500 TL olan sahayı ekler ve yayına alır. */
	private long openPitch(String owner) throws Exception {
		long pitchId = idOf(addPitch(owner).andExpect(status().isCreated()));
		saveHours(owner, pitchId).andExpect(status().isOk());
		savePrices(owner, pitchId).andExpect(status().isOk());
		call("POST", "/api/business/pitches/" + pitchId + "/publish", owner, null).andExpect(status().isOk());
		return pitchId;
	}

	private ResultActions apply(String owner, String name, String address) throws Exception {
		long districtId = idOf(call("GET", "/api/provinces", null, null), "$[0].districts[0].id");
		return call("PUT", "/api/business/application", owner, """
				{"name": "%s", "phone": "+902160000000", "districtId": %d, "address": "%s",
				 "taxNumber": "1234567890"}"""
				.formatted(name, districtId, address));
	}

	private long findBusiness(String status) throws Exception {
		return idOf(call("GET", "/api/admin/businesses?status=" + status, admin, null), "$.items[0].id");
	}

	private ResultActions addPitch(String owner) throws Exception {
		return call("POST", "/api/business/pitches", owner, """
				{"name": "A Sahası", "covered": true, "playersPerSide": 7, "hasShower": true,
				 "hasParking": false}""");
	}

	private ResultActions saveHours(String login, long pitchId) throws Exception {
		List<String> days = new ArrayList<>();
		for (int day = 1; day <= 7; day++) {
			days.add("{\"dayOfWeek\": " + day + ", \"openHour\": 16, \"closeHour\": 2}");
		}
		return call("PUT", "/api/business/pitches/" + pitchId + "/working-hours", login,
				"{\"validFrom\": null, \"days\": " + days + "}");
	}

	private ResultActions savePrices(String login, long pitchId) throws Exception {
		return call("PUT", "/api/business/pitches/" + pitchId + "/prices", login, """
				{"weekdayDay": 900, "weekdayEvening": 1500, "weekendDay": 1200, "weekendEvening": 1800,
				 "eveningStartHour": 18}""");
	}

	/** Hesabı olmayan kişiyi davet eder; kişi kabul eder, çalışan oturumu döner. */
	private String hire(String owner, String email) throws Exception {
		call("POST", "/api/business/invitations", owner, """
				{"wantedCount": 1, "people": [{"fullName": "Örnek Çalışan", "email": "%s"}]}""".formatted(email))
				.andExpect(status().isCreated());
		return loginOf(call("POST", "/api/invitations/accept", null, """
				{"email": "%s", "code": "%s", "phone": "%s", "password": "%s"}"""
				.formatted(email, mail.lastCodeFor(email), nextPhone(), PASSWORD)).andExpect(status().isOk()));
	}

	private ResultActions addPhoneBooking(String login, long pitchId, Instant startsAt) throws Exception {
		return call("POST", "/api/business/pitches/" + pitchId + "/phone-bookings", login, """
				{"startsAt": "%s", "customerName": "Örnek Müşteri", "customerPhone": "+905000000000"}"""
				.formatted(startsAt));
	}

	// Rezervasyon, yorum ve ilan

	/** Salı gününün saati. */
	private Instant slot(int hour) {
		return TurkeyTime.at(tuesday, hour);
	}

	private ResultActions hold(String player, long pitchId, Instant startsAt) throws Exception {
		return call("POST", "/api/bookings", player, """
				{"pitchId": %d, "startsAt": "%s"}""".formatted(pitchId, startsAt));
	}

	private ResultActions pay(String player, long bookingId, UUID requestId, String cardNumber) throws Exception {
		return call("POST", "/api/bookings/" + bookingId + "/payments", player, """
				{"requestId": "%s", "cardHolder": "Örnek Oyuncu", "cardNumber": "%s", "expiry": "12/40",
				 "cvv": "123"}"""
				.formatted(requestId, cardNumber));
	}

	/** Saati ayırır ve öder. */
	private long book(String player, long pitchId, Instant startsAt) throws Exception {
		long bookingId = idOf(hold(player, pitchId, startsAt).andExpect(status().isCreated()));
		pay(player, bookingId, UUID.randomUUID(), GOOD_CARD).andExpect(jsonPath("$.status").value("SUCCEEDED"));
		return bookingId;
	}

	private ResultActions review(String player, long bookingId, int rating) throws Exception {
		return call("POST", "/api/bookings/" + bookingId + "/review", player, """
				{"rating": %d, "comment": "Zemin iyiydi."}""".formatted(rating));
	}

	/** Bir forvet arayan ilan. */
	private ResultActions openAd(String player, long bookingId) throws Exception {
		return call("POST", "/api/ads", player, """
				{"bookingId": %d, "positions": [{"position": "FORWARD", "level": "INTERMEDIATE", "neededCount": 1,
				 "feePerPerson": 150}]}""".formatted(bookingId));
	}

	private ResultActions sendRequest(String player, long adId, long positionId) throws Exception {
		return call("POST", "/api/ads/" + adId + "/requests", player, """
				{"positionId": %d}""".formatted(positionId));
	}

	/** action, isteğin adresinin sonudur: accept, remove veya leave. */
	private ResultActions answer(String player, long requestId, String action) throws Exception {
		return call("POST", "/api/join-requests/" + requestId + "/" + action, player, null);
	}

	// Kontroller

	private ResultActions searchPitch(String name) throws Exception {
		return call("GET", "/api/pitches?search=" + name, null, null).andExpect(status().isOk());
	}

	private void assertSlot(long pitchId, LocalDate date, int hour, boolean available) throws Exception {
		call("GET", "/api/pitches/" + pitchId + "/slots?date=" + date, null, null)
				.andExpect(jsonPath("$.slots[?(@.startsAt == '" + TurkeyTime.at(date, hour) + "')].available",
						contains(available)));
	}

	private void assertRating(long pitchId, double rating) throws Exception {
		call("GET", "/api/pitches/" + pitchId, null, null).andExpect(jsonPath("$.averageRating").value(rating));
	}

	/** Kişinin bütün bildirimlerinin türleri, en yenisi başta. */
	private void assertNotifications(String login, String... types) throws Exception {
		call("GET", "/api/notifications", login, null).andExpect(jsonPath("$.items[*].type", contains(types)));
	}

	/** Kişi ilanı açamıyor da olabilir; cevabın hiçbir yerinde bu numara geçmez. */
	private void assertNoPhone(String login, long adId, String phone) throws Exception {
		String ad = call("GET", "/api/ads/" + adId, login, null).andReturn().getResponse().getContentAsString();
		assertThat(ad).doesNotContain(phone);
	}

	// İstek

	private ResultActions call(String method, String url, String login, String body) throws Exception {
		MockHttpServletRequestBuilder request = request(HttpMethod.valueOf(method), url);
		if (login != null) {
			request.header("Authorization", login);
		}
		if (body != null) {
			request.contentType(MediaType.APPLICATION_JSON).content(body);
		}
		return mvc.perform(request);
	}

	private <T> T read(ResultActions response, String path) throws Exception {
		return JsonPath.read(response.andReturn().getResponse().getContentAsString(), path);
	}

	private long idOf(ResultActions response) throws Exception {
		return idOf(response, "$.id");
	}

	private long idOf(ResultActions response, String path) throws Exception {
		Number id = read(response, path);
		return id.longValue();
	}

}
