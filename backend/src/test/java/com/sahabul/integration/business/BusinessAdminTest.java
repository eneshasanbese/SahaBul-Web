package com.sahabul.integration.business;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.Business;
import com.sahabul.entity.District;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.User;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.BusinessRepository;
import com.sahabul.repository.DistrictRepository;
import com.sahabul.repository.PitchRepository;
import com.sahabul.repository.UserRepository;
import com.sahabul.service.interfaces.IBusinessAdminService;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import jakarta.persistence.EntityManagerFactory;
import java.time.Instant;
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
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class BusinessAdminTest {

	private static final Instant MONDAY = Instant.parse("2026-12-21T09:00:00Z");

	private static final Instant TUESDAY = Instant.parse("2026-12-22T09:00:00Z");

	private static final Instant WEDNESDAY = Instant.parse("2026-12-23T09:00:00Z");

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private DistrictRepository districtRepository;

	@Autowired
	private BusinessRepository businessRepository;

	@Autowired
	private PitchRepository pitchRepository;

	@Autowired
	private IBusinessAdminService businessAdminService;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TransactionTemplate transactions;

	private String adminAuthorization;

	private District kadikoy;

	/** Her test, hiç işletme yokken yöneticinin açık oturumuyla başlar. */
	@BeforeEach
	void saveAdmin() {
		jdbc.execute("TRUNCATE users CASCADE");
		clock.reset();
		adminAuthorization = testUsers.login(testUsers.create(UserRole.ADMIN));
		Long kadikoyId = jdbc.queryForObject("SELECT id FROM districts WHERE name = 'Kadıköy'", Long.class);
		kadikoy = districtRepository.findById(kadikoyId).orElseThrow();
	}

	// Liste

	@Test
	@DisplayName("Listede işletmenin yeri, sahibi, saha sayısı ve tarihleri yazar (FR-75)")
	void returnsBusinessSummary() throws Exception {
		Business business = saveBusiness("Merkez Halı Saha", BusinessStatus.APPROVED, MONDAY, TUESDAY);

		// STRICT: fazladan bir alan gelirse test başarısız olur
		list("APPROVED").andExpect(status().isOk()).andExpect(content().json("""
				{
				  "items": [{
				    "id": %d,
				    "name": "Merkez Halı Saha",
				    "districtName": "Kadıköy",
				    "provinceName": "İstanbul",
				    "ownerName": "%s",
				    "ownerSuspended": false,
				    "pitchCount": 0,
				    "submittedAt": "2026-12-21T09:00:00Z",
				    "decidedAt": "2026-12-22T09:00:00Z"
				  }],
				  "page": 0,
				  "size": 20,
				  "totalItems": 1,
				  "hasNext": false
				}
				""".formatted(business.getId(), business.getOwner().getFullName()), JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Bekleyen başvurulardan en eski gönderilen üsttedir (FR-75)")
	void listsOldestPendingFirst() throws Exception {
		// Kayıt sırası gönderilme sırasından bilerek farklıdır
		saveBusiness("Salı", BusinessStatus.PENDING, TUESDAY, null);
		saveBusiness("Çarşamba", BusinessStatus.PENDING, WEDNESDAY, null);
		saveBusiness("Pazartesi", BusinessStatus.PENDING, MONDAY, null);
		saveBusiness("Pazartesi 2", BusinessStatus.PENDING, MONDAY, null);

		list("PENDING").andExpect(jsonPath("$.items[*].name",
				contains("Pazartesi", "Pazartesi 2", "Salı", "Çarşamba")));
	}

	@Test
	@DisplayName("Onaylı işletmeler Türk alfabesiyle sıralanır (FR-75)")
	void listsApprovedByName() throws Exception {
		saveApproved("Zirve Spor");
		saveApproved("İnci Saha");
		saveApproved("Çınar Halı Saha");
		saveApproved("Irmak Saha");
		saveApproved("Can Spor");

		list("APPROVED").andExpect(jsonPath("$.items[*].name",
				contains("Can Spor", "Çınar Halı Saha", "Irmak Saha", "İnci Saha", "Zirve Spor")));
	}

	@Test
	@DisplayName("Aynı adlı onaylı işletmelerden önce kaydedilen üsttedir (FR-75)")
	void ordersSameNameById() throws Exception {
		Business first = saveApproved("Merkez Halı Saha");
		Business second = saveApproved("Merkez Halı Saha");

		list("APPROVED").andExpect(jsonPath("$.items[*].id",
				contains(first.getId().intValue(), second.getId().intValue())));
	}

	@Test
	@DisplayName("Reddedilen başvurulardan son reddedilen üsttedir (FR-75)")
	void listsNewestRejectedFirst() throws Exception {
		// İlk gönderilen en son reddedildi: sıra gönderilme zamanına bakmaz
		saveBusiness("Salı reddedildi", BusinessStatus.REJECTED, MONDAY, TUESDAY);
		saveBusiness("Salı reddedildi 2", BusinessStatus.REJECTED, MONDAY, TUESDAY);
		saveBusiness("Çarşamba reddedildi", BusinessStatus.REJECTED, MONDAY.minusSeconds(60), WEDNESDAY);

		list("REJECTED").andExpect(jsonPath("$.items[*].name",
				contains("Çarşamba reddedildi", "Salı reddedildi 2", "Salı reddedildi")));
	}

	@Test
	@DisplayName("Saha sayısı her işletmenin kendi sahalarını sayar (FR-75)")
	void countsPitches() throws Exception {
		Business twoPitches = saveApproved("A Spor");
		savePitch(twoPitches);
		savePitch(twoPitches);
		savePitch(saveApproved("B Spor"));
		saveApproved("C Spor");

		list("APPROVED").andExpect(jsonPath("$.items[*].pitchCount", contains(2, 1, 0)));
	}

	@Test
	@DisplayName("Sahibi askıda olan işletme listede belli olur (FR-75)")
	void marksSuspendedOwner() throws Exception {
		saveApproved("A Spor");
		suspendOwner(saveApproved("B Spor"));

		list("APPROVED").andExpect(jsonPath("$.items[*].ownerSuspended", contains(false, true)));
	}

	@Test
	@DisplayName("Liste sayfalanır (FR-75)")
	void pagesList() throws Exception {
		saveApproved("A Spor");
		saveApproved("B Spor");
		saveApproved("C Spor");

		ResultActions firstPage = list("APPROVED&page=0&size=2");
		firstPage.andExpect(jsonPath("$.items[*].name", contains("A Spor", "B Spor")));
		firstPage.andExpect(jsonPath("$.totalItems").value(3));
		firstPage.andExpect(jsonPath("$.hasNext").value(true));

		ResultActions secondPage = list("APPROVED&page=1&size=2");
		secondPage.andExpect(jsonPath("$.items[*].name", contains("C Spor")));
		secondPage.andExpect(jsonPath("$.hasNext").value(false));
	}

	@Test
	@DisplayName("Listede kaç işletme olursa olsun sorgu sayısı artmaz")
	void readsPageWithSameNumberOfQueries() throws Exception {
		Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);

		savePitch(saveApproved("A Spor"));
		statistics.clear();
		list("APPROVED");
		long queriesForOneBusiness = statistics.getPrepareStatementCount();

		savePitch(saveApproved("B Spor"));
		savePitch(saveApproved("C Spor"));
		statistics.clear();
		list("APPROVED");

		assertThat(statistics.getPrepareStatementCount()).isEqualTo(queriesForOneBusiness);
	}

	@ParameterizedTest
	@CsvSource({
			// Durum yazılmamış, durum yanlış yazılmış, sayfa çok büyük
			"/api/admin/businesses,                        INVALID_REQUEST",
			"/api/admin/businesses?status=X,               INVALID_REQUEST",
			"/api/admin/businesses?status=PENDING&size=51, VALIDATION_FAILED"
	})
	@DisplayName("Durumu olmayan veya sayfası çok büyük liste isteği reddedilir")
	void rejectsInvalidListRequest(String address, String code) throws Exception {
		ResultActions response = mvc.perform(get(address).header("Authorization", adminAuthorization));

		response.andExpect(status().isBadRequest());
		response.andExpect(jsonPath("$.code").value(code));
	}

	// Arama

	@ParameterizedTest
	@CsvSource({
			"ırmak,     Irmak Saha",
			"IRMAK,     Irmak Saha",
			"'  İNCİ ', İnci Saha",
			"çınar halı, Çınar Halı Saha",
			"nar,       Çınar Halı Saha",
			"%,         %50 Saha"
	})
	@DisplayName("Ad araması büyük-küçük harfe bakmaz ve adın her yerinde arar (FR-75, FR-22)")
	void findsByName(String search, String expectedName) throws Exception {
		saveApproved("Irmak Saha");
		saveApproved("İnci Saha");
		saveApproved("Çınar Halı Saha");
		saveApproved("%50 Saha");

		ResultActions response = search("APPROVED", search);

		response.andExpect(jsonPath("$.items[*].name", contains(expectedName)));
		response.andExpect(jsonPath("$.totalItems").value(1));
	}

	@ParameterizedTest
	// SQL aramasında _ "herhangi bir karakter" demektir, burada düz karakterdir
	@ValueSource(strings = {"irmak", "_", "olmayan ad"})
	@DisplayName("Adında aranan yazı geçmeyen işletme bulunmaz (FR-75, FR-22)")
	void findsNothing(String search) throws Exception {
		saveApproved("Irmak Saha");

		search("APPROVED", search).andExpect(jsonPath("$.items", hasSize(0)));
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "   "})
	@DisplayName("Boş arama bütün işletmeleri döndürür (FR-75, FR-22)")
	void ignoresBlankSearch(String search) throws Exception {
		saveApproved("Irmak Saha");
		saveApproved("İnci Saha");

		search("APPROVED", search).andExpect(jsonPath("$.items", hasSize(2)));
	}

	@Test
	@DisplayName("Arama yalnız seçilen durumdaki işletmelerde yapılır (FR-75)")
	void searchesOnlyGivenStatus() throws Exception {
		saveApproved("Merkez Onaylı");
		saveBusiness("Merkez Bekleyen", BusinessStatus.PENDING, MONDAY, null);

		search("APPROVED", "merkez").andExpect(jsonPath("$.items[*].name", contains("Merkez Onaylı")));
	}

	// Bekleyen sayısı

	@Test
	@DisplayName("Bekleyen sayısına yalnız karar bekleyen başvurular girer (FR-75)")
	void countsOnlyPending() throws Exception {
		saveBusiness("A Spor", BusinessStatus.PENDING, MONDAY, null);
		saveBusiness("B Spor", BusinessStatus.PENDING, MONDAY, null);
		saveBusiness("C Spor", BusinessStatus.APPROVED, MONDAY, TUESDAY);
		saveBusiness("D Spor", BusinessStatus.REJECTED, MONDAY, TUESDAY);

		pendingCount().andExpect(status().isOk())
				.andExpect(content().json("{\"count\": 2}", JsonCompareMode.STRICT));
	}

	// Ayrıntı

	@Test
	@DisplayName("Ayrıntıda başvurunun bütün bilgileri ve ret gerekçesi yazar (FR-12)")
	void returnsDetail() throws Exception {
		Business business = saveBusiness("Merkez Halı Saha", BusinessStatus.REJECTED, MONDAY, TUESDAY);

		detail(business.getId()).andExpect(status().isOk()).andExpect(content().json("""
				{
				  "id": %d,
				  "name": "Merkez Halı Saha",
				  "status": "REJECTED",
				  "ownerName": "%s",
				  "ownerEmail": "%s",
				  "phone": "+902160000000",
				  "districtName": "Kadıköy",
				  "provinceName": "İstanbul",
				  "address": "Örnek Mah. 1. Sok. No: 1",
				  "taxNumber": "%s",
				  "rejectionReason": "Açık adres eksik.",
				  "submittedAt": "2026-12-21T09:00:00Z",
				  "decidedAt": "2026-12-22T09:00:00Z",
				  "pitches": []
				}
				""".formatted(business.getId(), business.getOwner().getFullName(), business.getOwner().getEmail(),
				business.getTaxNumber()), JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Ayrıntıda işletmenin sahaları ekleniş sırasıyla ve durumlarıyla yazar (FR-75)")
	void returnsPitchesInDetail() throws Exception {
		Business business = saveApproved("Merkez Halı Saha");
		Pitch first = savePitch(business);
		first.setPublished(true);
		pitchRepository.save(first);
		Pitch second = savePitch(business);
		savePitch(saveApproved("Başka İşletme"));

		detail(business.getId()).andExpect(status().isOk()).andExpect(content().json("""
				{"pitches": [
				  {"id": %d, "name": "A Sahası", "status": "HOURS_MISSING"},
				  {"id": %d, "name": "A Sahası", "status": "UNPUBLISHED"}
				]}""".formatted(first.getId(), second.getId())))
				.andExpect(jsonPath("$.pitches[*].id",
						contains(first.getId().intValue(), second.getId().intValue())))
				.andExpect(jsonPath("$.pitches[0].length()").value(3));
	}

	// Onay ve ret

	@Test
	@DisplayName("Onaylanan işletmenin sahibi artık onaylı sayılır (FR-12)")
	void approvesApplication() throws Exception {
		Business business = saveBusiness("Merkez Halı Saha", BusinessStatus.PENDING, MONDAY, null);
		String ownerAuthorization = testUsers.login(business.getOwner());

		approve(business.getId()).andExpect(status().isNoContent());

		Business approved = businessRepository.findById(business.getId()).orElseThrow();
		assertThat(approved.getStatus()).isEqualTo(BusinessStatus.APPROVED);
		assertThat(approved.getDecidedAt()).isNotNull();
		assertThat(approved.getSubmittedAt()).isEqualTo(MONDAY);
		mvc.perform(get("/api/account").header("Authorization", ownerAuthorization))
				.andExpect(jsonPath("$.businessApproved").value(true));
	}

	@Test
	@DisplayName("Reddedilen başvuruya yöneticinin gerekçesi yazılır (FR-12)")
	void rejectsApplication() throws Exception {
		Business business = saveBusiness("Merkez Halı Saha", BusinessStatus.PENDING, MONDAY, null);

		reject(business.getId(), "  Açık adres eksik. ").andExpect(status().isNoContent());

		Business rejected = businessRepository.findById(business.getId()).orElseThrow();
		assertThat(rejected.getStatus()).isEqualTo(BusinessStatus.REJECTED);
		assertThat(rejected.getRejectionReason()).isEqualTo("Açık adres eksik.");
		assertThat(rejected.getDecidedAt()).isNotNull();
	}

	@Test
	@DisplayName("Onay, sahibe işletmenin adıyla tek bildirim gönderir (FR-58)")
	void notifiesOwnerOfApproval() throws Exception {
		Business business = saveBusiness("Merkez Halı Saha", BusinessStatus.PENDING, MONDAY, null);

		approve(business.getId());

		assertOnlyNotification(business, "İşletmen onaylandı", "Merkez Halı Saha");
	}

	@Test
	@DisplayName("Ret, sahibe gerekçeye yönlendiren tek bildirim gönderir (FR-58)")
	void notifiesOwnerOfRejection() throws Exception {
		Business business = saveBusiness("Merkez Halı Saha", BusinessStatus.PENDING, MONDAY, null);

		reject(business.getId(), "Açık adres eksik.");

		assertOnlyNotification(business, "Başvurun reddedildi", "Gerekçeyi görmek için dokun.");
	}

	@ParameterizedTest
	@ValueSource(strings = {"{}", "{\"reason\": \"   \"}"})
	@DisplayName("Gerekçe yazmadan başvuru reddedilemez (FR-12)")
	void requiresReason(String body) throws Exception {
		Business business = saveBusiness("Merkez Halı Saha", BusinessStatus.PENDING, MONDAY, null);

		ResultActions response = rejectWithBody(business.getId(), body);

		response.andExpect(status().isBadRequest());
		response.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		response.andExpect(jsonPath("$.fieldErrors[0].field").value("reason"));
		response.andExpect(jsonPath("$.fieldErrors[0].message").value("Gerekçeyi yaz."));
		pendingCount().andExpect(jsonPath("$.count").value(1));
	}

	@Test
	@DisplayName("Gerekçe en çok 500 karakterdir (FR-12)")
	void limitsReasonLength() throws Exception {
		Business business = saveBusiness("Merkez Halı Saha", BusinessStatus.PENDING, MONDAY, null);

		ResultActions tooLong = reject(business.getId(), "a".repeat(501));
		ResultActions longest = reject(business.getId(), "a".repeat(500));

		tooLong.andExpect(status().isBadRequest());
		tooLong.andExpect(jsonPath("$.fieldErrors[0].message").value("Gerekçe en çok 500 karakter olabilir."));
		longest.andExpect(status().isNoContent());
	}

	@ParameterizedTest
	@EnumSource(value = BusinessStatus.class, names = {"APPROVED", "REJECTED"})
	@DisplayName("Sonuçlanmış başvuruya yeniden karar verilemez (FR-12)")
	void rejectsSecondDecision(BusinessStatus decidedStatus) throws Exception {
		Business business = saveBusiness("Merkez Halı Saha", decidedStatus, MONDAY, TUESDAY);

		ResultActions approval = approve(business.getId());
		ResultActions rejection = reject(business.getId(), "Başka gerekçe.");

		assertAlreadyDecided(approval);
		assertAlreadyDecided(rejection);
		Business unchanged = businessRepository.findById(business.getId()).orElseThrow();
		assertThat(unchanged.getStatus()).isEqualTo(decidedStatus);
		assertThat(unchanged.getRejectionReason()).isEqualTo(business.getRejectionReason());
		assertThat(unchanged.getDecidedAt()).isEqualTo(TUESDAY);
		assertThat(notificationCount(business.getOwner())).isZero();
	}

	@Test
	@DisplayName("Olmayan işletmenin ayrıntısı açılmaz, başvurusu sonuçlandırılamaz (FR-12)")
	void rejectsUnknownBusiness() throws Exception {
		detail(999999L).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
		approve(999999L).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
		reject(999999L, "Açık adres eksik.").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	@Test
	@DisplayName("Askıdaki sahibin başvurusu listede ve sayıda kalır, sonuçlandırılabilir (FR-12)")
	void decidesApplicationOfSuspendedOwner() throws Exception {
		Business business = saveBusiness("Merkez Halı Saha", BusinessStatus.PENDING, MONDAY, null);
		suspendOwner(business);

		list("PENDING").andExpect(jsonPath("$.items", hasSize(1)));
		pendingCount().andExpect(jsonPath("$.count").value(1));
		approve(business.getId()).andExpect(status().isNoContent());
	}

	@Test
	@DisplayName("Aynı anda gelen onay ve retten yalnız ilki geçerli olur, sahibe tek bildirim gider (FR-12)")
	void acceptsOnlyOneOfSimultaneousDecisions() throws Exception {
		Business business = saveBusiness("Merkez Halı Saha", BusinessStatus.PENDING, MONDAY, null);

		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			// Onayın transaction'ı bitene kadar işletmenin satırı kilitli kalır
			Future<ResultActions> rejection = transactions.execute(transaction -> {
				businessAdminService.approve(business.getId());
				Future<ResultActions> waitingRequest = executor
						.submit(() -> reject(business.getId(), "Açık adres eksik."));
				// Kilit yüzünden ret 1 saniyede bitemez
				assertThrows(TimeoutException.class, () -> waitingRequest.get(1, TimeUnit.SECONDS));
				return waitingRequest;
			});

			assertAlreadyDecided(rejection.get(10, TimeUnit.SECONDS));
		}
		assertOnlyNotification(business, "İşletmen onaylandı", "Merkez Halı Saha");
	}

	// Yetki

	@ParameterizedTest
	@CsvSource({
			"GET, /api/admin/businesses?status=PENDING",
			"GET, /api/admin/businesses/pending-count",
			"GET, /api/admin/businesses/1",
			"POST, /api/admin/businesses/1/approve",
			"POST, /api/admin/businesses/1/reject"
	})
	@DisplayName("Giriş yapmayan kişi yöneticinin işletme adreslerini kullanamaz (FR-10)")
	void rejectsAnonymous(String method, String address) throws Exception {
		mvc.perform(request(HttpMethod.valueOf(method), address)).andExpect(status().isUnauthorized());
	}

	@ParameterizedTest
	@EnumSource(value = UserRole.class, names = {"PLAYER", "OWNER", "EMPLOYEE"})
	@DisplayName("Oyuncu, sahip ve çalışan yöneticinin işletme adreslerini kullanamaz (FR-10)")
	void rejectsOtherRoles(UserRole role) throws Exception {
		Business business = saveBusiness("Merkez Halı Saha", BusinessStatus.PENDING, MONDAY, null);
		// Yardımcı metotlar isteği artık bu kişinin oturumuyla gönderir
		adminAuthorization = testUsers.login(testUsers.create(role));

		list("PENDING").andExpect(status().isForbidden());
		pendingCount().andExpect(status().isForbidden());
		detail(business.getId()).andExpect(status().isForbidden());
		approve(business.getId()).andExpect(status().isForbidden());
		reject(business.getId(), "Açık adres eksik.").andExpect(status().isForbidden());
	}

	// Yardımcılar: istekler

	private ResultActions list(String statusAndPage) throws Exception {
		return mvc.perform(get("/api/admin/businesses?status=" + statusAndPage)
				.header("Authorization", adminAuthorization));
	}

	private ResultActions search(String businessStatus, String search) throws Exception {
		return mvc.perform(get("/api/admin/businesses")
				.param("status", businessStatus)
				.param("search", search)
				.header("Authorization", adminAuthorization));
	}

	private ResultActions pendingCount() throws Exception {
		return mvc.perform(get("/api/admin/businesses/pending-count").header("Authorization", adminAuthorization));
	}

	private ResultActions detail(Long businessId) throws Exception {
		return mvc.perform(get("/api/admin/businesses/" + businessId).header("Authorization", adminAuthorization));
	}

	private ResultActions approve(Long businessId) throws Exception {
		return mvc.perform(post("/api/admin/businesses/" + businessId + "/approve")
				.header("Authorization", adminAuthorization));
	}

	private ResultActions reject(Long businessId, String reason) throws Exception {
		return rejectWithBody(businessId, "{\"reason\": \"" + reason + "\"}");
	}

	private ResultActions rejectWithBody(Long businessId, String body) throws Exception {
		return mvc.perform(post("/api/admin/businesses/" + businessId + "/reject")
				.header("Authorization", adminAuthorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}

	// Yardımcılar: kayıtlar

	private Business saveApproved(String name) {
		return saveBusiness(name, BusinessStatus.APPROVED, MONDAY, TUESDAY);
	}

	/** Yeni bir sahip ve onun Kadıköy'deki işletmesi kaydedilir. */
	private Business saveBusiness(String name, BusinessStatus businessStatus, Instant submittedAt, Instant decidedAt) {
		User owner = testUsers.create(UserRole.OWNER);

		Business business = new Business();
		business.setOwner(owner);
		business.setDistrict(kadikoy);
		business.setName(name);
		business.setPhone("+902160000000");
		business.setAddress("Örnek Mah. 1. Sok. No: 1");
		// Sahibin kimliği, her işletmenin farklı vergi numarası olmasını sağlar
		business.setTaxNumber("1000" + owner.getId());
		business.setStatus(businessStatus);
		business.setSubmittedAt(submittedAt);
		business.setDecidedAt(decidedAt);
		if (businessStatus == BusinessStatus.REJECTED) {
			business.setRejectionReason("Açık adres eksik.");
		}
		return businessRepository.save(business);
	}

	private Pitch savePitch(Business business) {
		Pitch pitch = new Pitch();
		pitch.setBusiness(business);
		pitch.setName("A Sahası");
		pitch.setPlayersPerSide(7);
		return pitchRepository.save(pitch);
	}

	private void suspendOwner(Business business) {
		User owner = business.getOwner();
		owner.setSuspendedAt(Instant.now());
		userRepository.save(owner);
	}

	private Integer notificationCount(User owner) {
		return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE user_id = ?", Integer.class,
				owner.getId());
	}

	// Yardımcılar: kontroller

	private void assertAlreadyDecided(ResultActions response) throws Exception {
		response.andExpect(status().isConflict());
		response.andExpect(jsonPath("$.code").value("APPLICATION_ALREADY_DECIDED"));
		response.andExpect(jsonPath("$.detail").value("Bu başvuru zaten sonuçlanmış."));
	}

	/** Sahibin bildirim listesinde yalnız bu bildirim vardır ve işletmeyi açar. */
	private void assertOnlyNotification(Business business, String title, String body) throws Exception {
		String ownerAuthorization = testUsers.login(business.getOwner());

		ResultActions notifications = mvc.perform(get("/api/notifications")
				.header("Authorization", ownerAuthorization));

		notifications.andExpect(jsonPath("$.items", hasSize(1)));
		notifications.andExpect(jsonPath("$.items[0].type").value("APPLICATION_DECIDED"));
		notifications.andExpect(jsonPath("$.items[0].title").value(title));
		notifications.andExpect(jsonPath("$.items[0].body").value(body));
		notifications.andExpect(jsonPath("$.items[0].targetType").value("BUSINESS"));
		notifications.andExpect(jsonPath("$.items[0].targetId").value(business.getId()));
	}

}
