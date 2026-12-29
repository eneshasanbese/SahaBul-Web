package com.sahabul.integration.business;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.Business;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.ForbiddenException;
import com.sahabul.repository.BusinessRepository;
import com.sahabul.service.interfaces.IBusinessService;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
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
class ApplicationTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private BusinessRepository businessRepository;

	@Autowired
	private IBusinessService businessService;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private TransactionTemplate transactions;

	private User owner;

	private String authorization;

	private User otherOwner;

	private String otherAuthorization;

	private String adminAuthorization;

	private Long kadikoyId;

	private Long cankayaId;

	/** Her test, henüz başvurmamış iki sahip ve bir yöneticiyle başlar. */
	@BeforeEach
	void saveUsers() {
		jdbc.execute("TRUNCATE users CASCADE");
		clock.reset();
		owner = testUsers.create(UserRole.OWNER);
		authorization = testUsers.login(owner);
		otherOwner = testUsers.create(UserRole.OWNER);
		otherAuthorization = testUsers.login(otherOwner);
		adminAuthorization = testUsers.login(testUsers.create(UserRole.ADMIN));
		kadikoyId = jdbc.queryForObject("SELECT id FROM districts WHERE name = 'Kadıköy'", Long.class);
		cankayaId = jdbc.queryForObject("SELECT id FROM districts WHERE name = 'Çankaya'", Long.class);
	}

	// Başvuru

	@Test
	@DisplayName("Başvuru göndermemiş sahibin işletmesi yoktur, cevap 204'tür (FR-11)")
	void returnsNothingBeforeApplication() throws Exception {
		ResultActions response = myBusiness(authorization);

		response.andExpect(status().isNoContent());
		response.andExpect(content().string(""));
	}

	@Test
	@DisplayName("Başvuru bekleyen olarak kaydedilir ve alanların başındaki, sonundaki boşluklar atılır (FR-11)")
	void savesApplication() throws Exception {
		String expected = """
				{
				  "status": "PENDING",
				  "name": "Merkez Halı Saha",
				  "phone": "+902160000000",
				  "provinceId": 34,
				  "provinceName": "İstanbul",
				  "districtId": %d,
				  "districtName": "Kadıköy",
				  "address": "Örnek Mah. 1. Sok. No: 1",
				  "taxNumber": "1234567890",
				  "rejectionReason": null
				}
				""".formatted(kadikoyId);

		ResultActions response = apply(authorization, """
				{
				  "name": "  Merkez Halı Saha ",
				  "phone": " +902160000000 ",
				  "districtId": %d,
				  "address": " Örnek Mah. 1. Sok. No: 1  ",
				  "taxNumber": " 1234567890 "
				}
				""".formatted(kadikoyId));

		// STRICT: fazladan bir alan gelirse test başarısız olur
		response.andExpect(status().isOk());
		response.andExpect(content().json(expected, JsonCompareMode.STRICT));
		myBusiness(authorization).andExpect(content().json(expected, JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Sahip yalnız kendi işletmesini görür (FR-10)")
	void returnsOnlyOwnBusiness() throws Exception {
		apply(authorization, application());

		myBusiness(otherAuthorization).andExpect(status().isNoContent());
	}

	@Test
	@DisplayName("Karar bekleyen başvuru değiştirilemez, bilgileri aynı kalır (FR-12)")
	void rejectsChangeWhilePending() throws Exception {
		apply(authorization, application());

		ResultActions response = apply(authorization, application().replace("Merkez Halı Saha", "Başka Ad"));

		response.andExpect(status().isConflict());
		response.andExpect(jsonPath("$.code").value("APPLICATION_NOT_EDITABLE"));
		response.andExpect(jsonPath("$.detail").value("Başvuru şu an değiştirilemez."));
		myBusiness(authorization).andExpect(jsonPath("$.name").value("Merkez Halı Saha"));
	}

	@Test
	@DisplayName("Onaylanan işletme yeniden başvuramaz (FR-12)")
	void rejectsApplicationAfterApproval() throws Exception {
		apply(authorization, application());
		approve(owner);

		ResultActions response = apply(authorization, application());

		response.andExpect(status().isConflict());
		response.andExpect(jsonPath("$.code").value("APPLICATION_NOT_EDITABLE"));
		myBusiness(authorization).andExpect(jsonPath("$.status").value("APPROVED"));
	}

	// Ret ve yeniden gönderme

	@Test
	@DisplayName("Reddedilen başvurunun gerekçesini sahip görür (FR-12)")
	void showsRejectionReason() throws Exception {
		apply(authorization, application());
		reject(owner, "Açık adres eksik.");

		ResultActions response = myBusiness(authorization);

		response.andExpect(jsonPath("$.status").value("REJECTED"));
		response.andExpect(jsonPath("$.rejectionReason").value("Açık adres eksik."));
	}

	@Test
	@DisplayName("Reddedilen başvuru düzeltilip gönderilince aynı kayıt yeniden bekleyen olur (FR-12)")
	void resubmitsRejectedApplication() throws Exception {
		apply(authorization, application());
		reject(owner, "Vergi numarası yanlış.");
		Business rejected = savedBusiness(owner);
		clock.advance(Duration.ofHours(1));

		ResultActions response = apply(authorization, applicationWithTaxNumber("9876543210"));

		response.andExpect(status().isOk());
		response.andExpect(jsonPath("$.status").value("PENDING"));
		response.andExpect(jsonPath("$.taxNumber").value("9876543210"));
		response.andExpect(jsonPath("$.rejectionReason").isEmpty());
		Business resubmitted = savedBusiness(owner);
		assertThat(resubmitted.getId()).isEqualTo(rejected.getId());
		assertThat(resubmitted.getDecidedAt()).isNull();
		assertThat(resubmitted.getSubmittedAt()).isAfter(rejected.getSubmittedAt());
	}

	// Onaydan sonra bilgi değiştirme

	@Test
	@DisplayName("Onaylı işletmenin bilgileri yeniden onay istemeden değişir, gelen vergi numarası dikkate alınmaz (FR-68)")
	void changesApprovedBusiness() throws Exception {
		apply(authorization, application());
		approve(owner);

		ResultActions response = change(authorization, """
				{
				  "name": " Yeni Halı Saha ",
				  "phone": " +908500000000 ",
				  "districtId": %d,
				  "address": " Yeni Mah. 2. Sok. No: 2 ",
				  "taxNumber": "5555555555"
				}
				""".formatted(cankayaId));

		String expected = """
				{
				  "status": "APPROVED",
				  "name": "Yeni Halı Saha",
				  "phone": "+908500000000",
				  "provinceId": 6,
				  "provinceName": "Ankara",
				  "districtId": %d,
				  "districtName": "Çankaya",
				  "address": "Yeni Mah. 2. Sok. No: 2",
				  "taxNumber": "1234567890",
				  "rejectionReason": null
				}
				""".formatted(cankayaId);
		response.andExpect(status().isOk());
		response.andExpect(content().json(expected, JsonCompareMode.STRICT));
		myBusiness(authorization).andExpect(content().json(expected, JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Başvurmamış sahip işletme bilgisi değiştiremez (FR-12)")
	void rejectsChangeWithoutBusiness() throws Exception {
		ResultActions response = change(authorization, application());

		response.andExpect(status().isForbidden());
		response.andExpect(jsonPath("$.code").value("BUSINESS_NOT_APPROVED"));
		response.andExpect(jsonPath("$.detail").value("İşletmen henüz onaylanmadı."));
	}

	@Test
	@DisplayName("Başvurusu bekleyen sahip işletme bilgisi değiştiremez (FR-12)")
	void rejectsChangeOfPendingBusiness() throws Exception {
		apply(authorization, application());

		ResultActions response = change(authorization, application().replace("Merkez Halı Saha", "Başka Ad"));

		response.andExpect(status().isForbidden());
		response.andExpect(jsonPath("$.code").value("BUSINESS_NOT_APPROVED"));
		myBusiness(authorization).andExpect(jsonPath("$.name").value("Merkez Halı Saha"));
	}

	@Test
	@DisplayName("Başvurusu reddedilen sahip işletme bilgisi değiştiremez (FR-12)")
	void rejectsChangeOfRejectedBusiness() throws Exception {
		apply(authorization, application());
		reject(owner, "Açık adres eksik.");

		ResultActions response = change(authorization, application().replace("Merkez Halı Saha", "Başka Ad"));

		response.andExpect(status().isForbidden());
		response.andExpect(jsonPath("$.code").value("BUSINESS_NOT_APPROVED"));
		myBusiness(authorization).andExpect(jsonPath("$.name").value("Merkez Halı Saha"));
	}

	@Test
	@DisplayName("Onaylı işletmenin kimliği diğer modüllere verilir, onaysızınki verilmez (FR-12)")
	void givesIdOfApprovedBusiness() throws Exception {
		apply(authorization, application());
		apply(otherAuthorization, applicationWithTaxNumber("9876543210"));
		approve(owner);

		assertThat(businessService.approvedBusinessId(owner.getId())).isEqualTo(savedBusiness(owner).getId());
		assertThatThrownBy(() -> businessService.approvedBusinessId(otherOwner.getId()))
				.isInstanceOf(ForbiddenException.class)
				.hasMessage(ErrorCode.BUSINESS_NOT_APPROVED.name());
	}

	// Vergi numarası

	@Test
	@DisplayName("Başka başvuruda kullanılan vergi numarasıyla başvurulamaz (FR-11)")
	void rejectsUsedTaxNumber() throws Exception {
		apply(otherAuthorization, application());

		ResultActions response = apply(authorization, application());

		assertTaxNumberInUse(response);
		myBusiness(authorization).andExpect(status().isNoContent());
	}

	@Test
	@DisplayName("Reddedilen başvurunun vergi numarasını başka işletme kullanabilir (FR-11)")
	void allowsTaxNumberOfRejectedApplication() throws Exception {
		apply(otherAuthorization, application());
		reject(otherOwner, "Açık adres eksik.");

		apply(authorization, application()).andExpect(status().isOk());
	}

	@Test
	@DisplayName("Reddedilenin numarasını bu sırada başkası aldıysa yeniden gönderilemez, eski bilgileri kalır (FR-11)")
	void rejectsResubmissionWithUsedTaxNumber() throws Exception {
		apply(authorization, application());
		reject(owner, "Açık adres eksik.");
		apply(otherAuthorization, application());

		ResultActions response = apply(authorization, application().replace("Merkez Halı Saha", "Başka Ad"));

		assertTaxNumberInUse(response);
		ResultActions business = myBusiness(authorization);
		business.andExpect(jsonPath("$.status").value("REJECTED"));
		business.andExpect(jsonPath("$.name").value("Merkez Halı Saha"));
		business.andExpect(jsonPath("$.rejectionReason").value("Açık adres eksik."));
	}

	@ParameterizedTest
	// Son satırda Arap rakamları var; Java onları da rakam sayar ama numara yalnız 0-9 olabilir
	@ValueSource(strings = {"12 34", "12a", "-1234", "١٢٣٤"})
	@DisplayName("Vergi numarasında rakam dışında karakter olamaz (FR-11)")
	void rejectsNonDigitTaxNumber(String taxNumber) throws Exception {
		ResultActions response = apply(authorization, applicationWithTaxNumber(taxNumber));

		assertFieldError(response, "taxNumber", "Yalnız rakam yaz.");
	}

	@Test
	@DisplayName("Vergi numarası en çok 30 hanedir (FR-11)")
	void limitsTaxNumberLength() throws Exception {
		ResultActions tooLong = apply(authorization, applicationWithTaxNumber("1".repeat(31)));
		ResultActions longest = apply(authorization, applicationWithTaxNumber("1".repeat(30)));

		assertFieldError(tooLong, "taxNumber", "Vergi numarası en çok 30 hane olabilir.");
		longest.andExpect(status().isOk());
	}

	// Diğer alanlar

	@ParameterizedTest
	@ValueSource(strings = {"+902160000000", "+903120000000", "+904120000000", "+905000000000", "+908500000000"})
	@DisplayName("Cep telefonu, sabit hat ve 0850 numarasıyla başvurulur (FR-11)")
	void acceptsBusinessPhone(String phone) throws Exception {
		ResultActions response = apply(authorization, applicationWithPhone(phone));

		response.andExpect(status().isOk());
		response.andExpect(jsonPath("$.phone").value(phone));
	}

	@ParameterizedTest
	// Son iki satırda bir hane eksik ve bir hane fazladır
	@ValueSource(strings = {"+901160000000", "+906160000000", "+908510000000", "+90216000000", "+9021600000000"})
	@DisplayName("Biçimi yanlış işletme telefonuyla başvurulamaz (FR-11)")
	void rejectsInvalidPhone(String phone) throws Exception {
		ResultActions response = apply(authorization, applicationWithPhone(phone));

		assertFieldError(response, "phone", "Sabit hat 2, 3 veya 4 ile, 0850 numarası 850 ile başlar.");
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"{}",
			"""
			{"name": " ", "phone": " ", "districtId": null, "address": " ", "taxNumber": " "}
			"""
	})
	@DisplayName("Boş başvuruda beş alanın hatası birlikte döner (FR-11)")
	void returnsAllFieldErrors(String body) throws Exception {
		ResultActions response = apply(authorization, body);

		response.andExpect(status().isBadRequest());
		response.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		// Satırların sırası önemli değildir, beşi de gelmelidir
		response.andExpect(content().json("""
				{
				  "fieldErrors": [
				    {"field": "name", "message": "İşletme adını yaz."},
				    {"field": "phone", "message": "Cep telefonu 5 ile başlar ve 10 hanedir."},
				    {"field": "districtId", "message": "İlçe seç."},
				    {"field": "address", "message": "Açık adresi yaz."},
				    {"field": "taxNumber", "message": "Vergi numarasını yaz."}
				  ]
				}
				"""));
	}

	@Test
	@DisplayName("Bilgi değiştirirken boş bırakılan dört alanın hatası birlikte döner (FR-68)")
	void returnsAllFieldErrorsOnChange() throws Exception {
		apply(authorization, application());
		approve(owner);

		ResultActions response = change(authorization, "{}");

		response.andExpect(status().isBadRequest());
		response.andExpect(content().json("""
				{
				  "fieldErrors": [
				    {"field": "name", "message": "İşletme adını yaz."},
				    {"field": "phone", "message": "Cep telefonu 5 ile başlar ve 10 hanedir."},
				    {"field": "districtId", "message": "İlçe seç."},
				    {"field": "address", "message": "Açık adresi yaz."}
				  ]
				}
				"""));
	}

	@ParameterizedTest
	@CsvSource({
			"name,    Merkez Halı Saha,          150, İşletme adı en çok 150 karakter olabilir.",
			"address, Örnek Mah. 1. Sok. No: 1,  500, Açık adres en çok 500 karakter olabilir."
	})
	@DisplayName("İşletme adı en çok 150, açık adres en çok 500 karakterdir; kenardaki boşluklar sayılmaz (FR-11)")
	void limitsTextLength(String field, String text, int maxLength, String message) throws Exception {
		String longestText = "a".repeat(maxLength);

		ResultActions tooLong = apply(authorization, application().replace(text, longestText + "a"));
		ResultActions longest = apply(authorization, application().replace(text, " " + longestText + " "));

		assertFieldError(tooLong, field, message);
		longest.andExpect(status().isOk());
		longest.andExpect(jsonPath("$." + field).value(longestText));
	}

	@Test
	@DisplayName("Olmayan ilçeyle başvurulamaz, hata ilçe alanında görünür (FR-11)")
	void rejectsUnknownDistrict() throws Exception {
		ResultActions response = apply(authorization, application().replace(kadikoyId.toString(), "999999"));

		response.andExpect(status().isNotFound());
		response.andExpect(jsonPath("$.code").value("NOT_FOUND"));
		response.andExpect(jsonPath("$.fieldErrors", hasSize(1)));
		response.andExpect(jsonPath("$.fieldErrors[0].field").value("districtId"));
		response.andExpect(jsonPath("$.fieldErrors[0].message").value("İlçe seç."));
		myBusiness(authorization).andExpect(status().isNoContent());
	}

	// Aynı anda gelen istekler

	@Test
	@DisplayName("Aynı sahibin aynı anda gelen 4 başvurusundan yalnız biri kaydedilir (FR-11)")
	void acceptsOnlyOneOfSimultaneousApplications() throws Exception {
		Callable<Integer> request = () -> apply(authorization, application()).andReturn().getResponse().getStatus();

		List<Integer> statuses = new ArrayList<>();
		try (ExecutorService executor = Executors.newFixedThreadPool(4)) {
			for (Future<Integer> result : executor.invokeAll(List.of(request, request, request, request))) {
				statuses.add(result.get());
			}
		}

		assertThat(statuses).containsExactlyInAnyOrder(200, 409, 409, 409);
		assertThat(businessRepository.count()).isEqualTo(1);
	}

	@Test
	@DisplayName("Sahibin başka cihazdan gönderdiği başvuru kaydedilirken gelen ikinci başvuru reddedilir (FR-11)")
	void rejectsApplicationWhileOwnIsBeingSaved() throws Exception {
		ResultActions response = applyWhileBusinessIsBeingSaved(owner);

		response.andExpect(status().isConflict());
		response.andExpect(jsonPath("$.code").value("APPLICATION_NOT_EDITABLE"));
	}

	@Test
	@DisplayName("Aynı vergi numaralı başka başvuru kaydedilirken gelen başvuru reddedilir (FR-11)")
	void rejectsTaxNumberThatIsBeingSaved() throws Exception {
		ResultActions response = applyWhileBusinessIsBeingSaved(otherOwner);

		assertTaxNumberInUse(response);
	}

	@Test
	@DisplayName("Reddedilen başvuru aynı anda iki kez gönderilirse ikincisi, ilkinin bilgilerini ezemez (FR-12)")
	void rejectsSimultaneousResubmission() throws Exception {
		apply(authorization, application());
		reject(owner, "Açık adres eksik.");
		Long businessId = savedBusiness(owner).getId();

		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			// İlk gönderim: transaction bitene kadar işletmenin satırı kilitli kalır
			Future<ResultActions> second = transactions.execute(transaction -> {
				jdbc.update("""
						UPDATE businesses SET status = 'PENDING', rejection_reason = NULL, decided_at = NULL
						WHERE id = ?""", businessId);
				Future<ResultActions> waitingRequest = executor
						.submit(() -> apply(authorization, application().replace("Merkez Halı Saha", "Başka Ad")));
				// Kilit yüzünden ikinci istek 1 saniyede bitemez
				assertThrows(TimeoutException.class, () -> waitingRequest.get(1, TimeUnit.SECONDS));
				return waitingRequest;
			});

			ResultActions response = second.get(10, TimeUnit.SECONDS);
			response.andExpect(status().isConflict());
			response.andExpect(jsonPath("$.code").value("APPLICATION_NOT_EDITABLE"));
		}
		myBusiness(authorization).andExpect(jsonPath("$.name").value("Merkez Halı Saha"));
	}

	// Yetki

	@ParameterizedTest
	@CsvSource({
			"GET, /api/business",
			"PUT, /api/business",
			"PUT, /api/business/application"
	})
	@DisplayName("Giriş yapmayan kişi işletme adreslerini kullanamaz (FR-10)")
	void rejectsAnonymous(String method, String address) throws Exception {
		mvc.perform(request(HttpMethod.valueOf(method), address)).andExpect(status().isUnauthorized());
	}

	@ParameterizedTest
	@EnumSource(value = UserRole.class, names = {"PLAYER", "EMPLOYEE", "ADMIN"})
	@DisplayName("Oyuncu, çalışan ve yönetici işletme adreslerini kullanamaz (FR-10)")
	void rejectsOtherRoles(UserRole role) throws Exception {
		String notOwner = testUsers.login(testUsers.create(role));

		myBusiness(notOwner).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
		apply(notOwner, application()).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
		change(notOwner, application()).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
	}

	// Yardımcılar

	/** Doğru doldurulmuş başvuru; test yalnız ilgilendiği alanı değiştirir. */
	private String application() {
		return """
				{
				  "name": "Merkez Halı Saha",
				  "phone": "+902160000000",
				  "districtId": %d,
				  "address": "Örnek Mah. 1. Sok. No: 1",
				  "taxNumber": "1234567890"
				}
				""".formatted(kadikoyId);
	}

	private String applicationWithTaxNumber(String taxNumber) {
		return application().replace("1234567890", taxNumber);
	}

	private String applicationWithPhone(String phone) {
		return application().replace("+902160000000", phone);
	}

	private ResultActions myBusiness(String authorization) throws Exception {
		return mvc.perform(get("/api/business").header("Authorization", authorization));
	}

	private ResultActions apply(String authorization, String body) throws Exception {
		return mvc.perform(put("/api/business/application")
				.header("Authorization", authorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}

	private ResultActions change(String authorization, String body) throws Exception {
		return mvc.perform(put("/api/business")
				.header("Authorization", authorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}

	private void approve(User businessOwner) throws Exception {
		Long businessId = savedBusiness(businessOwner).getId();
		mvc.perform(post("/api/admin/businesses/" + businessId + "/approve")
				.header("Authorization", adminAuthorization))
				.andExpect(status().isNoContent());
	}

	private void reject(User businessOwner, String reason) throws Exception {
		Long businessId = savedBusiness(businessOwner).getId();
		mvc.perform(post("/api/admin/businesses/" + businessId + "/reject")
				.header("Authorization", adminAuthorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"reason": "%s"}
						""".formatted(reason)))
				.andExpect(status().isNoContent());
	}

	private Business savedBusiness(User businessOwner) {
		Long businessId = jdbc.queryForObject("SELECT id FROM businesses WHERE owner_id = ?", Long.class,
				businessOwner.getId());
		return businessRepository.findById(businessId).orElseThrow();
	}

	/** İlk sahibin işletmesi veritabanına yazılıp henüz kesinleşmemişken {@code owner} aynı numarayla başvurur. */
	private ResultActions applyWhileBusinessIsBeingSaved(User firstOwner) throws Exception {
		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			Future<ResultActions> second = transactions.execute(transaction -> {
				jdbc.update("""
						INSERT INTO businesses (owner_id, district_id, name, phone, address, tax_number, status, submitted_at)
						VALUES (?, ?, 'İlk Başvuru', '+902160000000', 'Örnek Mah. 1', '1234567890', 'PENDING', now())""",
						firstOwner.getId(), kadikoyId);
				Future<ResultActions> waitingRequest = executor.submit(() -> apply(authorization, application()));
				// Veritabanı ilk kaydın sonucunu beklediği için istek 1 saniyede bitemez
				assertThrows(TimeoutException.class, () -> waitingRequest.get(1, TimeUnit.SECONDS));
				return waitingRequest;
			});
			return second.get(10, TimeUnit.SECONDS);
		}
	}

	private void assertTaxNumberInUse(ResultActions response) throws Exception {
		response.andExpect(status().isConflict());
		response.andExpect(jsonPath("$.code").value("TAX_NUMBER_IN_USE"));
		response.andExpect(jsonPath("$.detail").value("Bu vergi numarasıyla başvuru yapılmış."));
		response.andExpect(jsonPath("$.fieldErrors", hasSize(1)));
		response.andExpect(jsonPath("$.fieldErrors[0].field").value("taxNumber"));
		response.andExpect(jsonPath("$.fieldErrors[0].message").value("Bu vergi numarasıyla başvuru yapılmış."));
	}

	private void assertFieldError(ResultActions response, String field, String message) throws Exception {
		response.andExpect(status().isBadRequest());
		response.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		response.andExpect(jsonPath("$.fieldErrors", hasSize(1)));
		response.andExpect(jsonPath("$.fieldErrors[0].field").value(field));
		response.andExpect(jsonPath("$.fieldErrors[0].message").value(message));
	}

}
