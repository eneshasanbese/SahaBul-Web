package com.sahabul.integration.exception;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.support.TestAccessRules;
import com.sahabul.support.TestControllerImpl;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Bütün hatalar aynı JSON biçiminde döner; türü application/problem+json'dır.
 * /api/test/errors/... adresleri, adında yazan hatayı bilerek fırlatır.
 */
@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestControllerImpl.class, TestAccessRules.class})
@SpringBootTest
@AutoConfigureMockMvc
class GlobalExceptionHandlerTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private TestUsers testUsers;

	// Cevabın biçimi

	@Test
	@DisplayName("Hata cevabında yalnız beş alan vardır (FR-10)")
	void responseHasOnlyKnownFields() throws Exception {
		ResultActions response = mvc.perform(get("/api/test/errors/not-found"));

		// STRICT: fazladan bir alan gelirse test başarısız olur
		response.andExpect(content().json("""
				{
				  "status": 404,
				  "title": "Not Found",
				  "detail": "Kayıt bulunamadı.",
				  "code": "NOT_FOUND",
				  "fieldErrors": []
				}
				""", JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Hatanın eklediği veri cevapta ayrı bir alan olur")
	void responseCarriesExtraData() throws Exception {
		ResultActions response = mvc.perform(get("/api/test/errors/extra-data"));

		response.andExpect(content().json("""
				{
				  "status": 409,
				  "title": "Conflict",
				  "detail": "Bu kayıt zaten var.",
				  "code": "CONFLICT",
				  "fieldErrors": [],
				  "bookingIds": [7, 8]
				}
				""", JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Hata iki alanı ilgilendiriyorsa cevapta ikisi de yazar")
	void responseCarriesTwoFieldErrors() throws Exception {
		ResultActions response = mvc.perform(get("/api/test/errors/two-fields"));

		response.andExpect(status().isConflict());
		response.andExpect(jsonPath("$.fieldErrors", hasSize(2)));
		response.andExpect(jsonPath("$.fieldErrors[0].field").value("email"));
		response.andExpect(jsonPath("$.fieldErrors[0].message").value("Bu e-posta kayıtlı."));
		response.andExpect(jsonPath("$.fieldErrors[1].field").value("phone"));
		response.andExpect(jsonPath("$.fieldErrors[1].message").value("Bu telefon kayıtlı."));
	}

	// Okunamayan istek

	@Test
	@DisplayName("Bozuk JSON 400 ve INVALID_REQUEST döner")
	void rejectsBrokenJson() throws Exception {
		ResultActions response = mvc.perform(post("/api/test/form")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{"));

		response.andExpect(status().isBadRequest());
		response.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
		response.andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
	}

	@Test
	@DisplayName("Eksik parametre 400 ve INVALID_REQUEST döner")
	void rejectsMissingParameter() throws Exception {
		// Adres "value" parametresini zorunlu tutar
		ResultActions response = mvc.perform(get("/api/test/number"));

		response.andExpect(status().isBadRequest());
		response.andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
	}

	@Test
	@DisplayName("Sayı yerine yazılan harf 400 ve INVALID_REQUEST döner")
	void rejectsParameterOfWrongType() throws Exception {
		ResultActions response = mvc.perform(get("/api/test/number?value=abc"));

		response.andExpect(status().isBadRequest());
		response.andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
	}

	@Test
	@DisplayName("Sayfa numarasına yazılan harf alan hatası sayılmaz, Spring'in açıklaması cevaba girmez")
	void rejectsPageOfWrongType() throws Exception {
		ResultActions response = mvc.perform(get("/api/test/page?page=abc"));

		response.andExpect(status().isBadRequest());
		response.andExpect(content().json("""
				{
				  "status": 400,
				  "title": "Bad Request",
				  "detail": "İstek okunamadı.",
				  "code": "INVALID_REQUEST",
				  "fieldErrors": []
				}
				""", JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Adresin desteklemediği metot 405 döner")
	void rejectsWrongMethod() throws Exception {
		ResultActions response = mvc.perform(get("/api/test/errors/method-not-allowed"));

		response.andExpect(status().isMethodNotAllowed());
		response.andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
	}

	@Test
	@DisplayName("Cevabı XML isteyen istek 406 döner, hata yine JSON'dır")
	void rejectsXmlResponse() throws Exception {
		ResultActions response = mvc.perform(get("/api/test/open").accept(MediaType.APPLICATION_XML));

		response.andExpect(status().isNotAcceptable());
		response.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
		response.andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
	}

	@Test
	@DisplayName("XML gövdeli istek 415 döner")
	void rejectsXmlBody() throws Exception {
		ResultActions response = mvc.perform(post("/api/test/form")
				.contentType(MediaType.APPLICATION_XML)
				.content("<form/>"));

		response.andExpect(status().isUnsupportedMediaType());
		response.andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
	}

	// Doğrulama

	@Test
	@DisplayName("Kurala uymayan alanlar 400 ve VALIDATION_FAILED ile, mesajlarıyla döner")
	void returnsValidationErrors() throws Exception {
		// Ad 3 harften kısa, kişi sayısı 1'den küçük
		ResultActions response = mvc.perform(post("/api/test/form")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"name": "Al", "count": 0}
						"""));

		// LENIENT: iki alan hatasının sırası önemli değildir
		response.andExpect(status().isBadRequest());
		response.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
		response.andExpect(content().json("""
				{
				  "code": "VALIDATION_FAILED",
				  "fieldErrors": [
				    {"field": "name", "message": "Ad en az 3 harf olmalı."},
				    {"field": "count", "message": "Kişi sayısı en az 1 olmalı."}
				  ]
				}
				""", JsonCompareMode.LENIENT));
	}

	@Test
	@DisplayName("Boş alana yalnız boş olduğu söylenir, ayrıca kısa olduğu söylenmez")
	void returnsOnlyBlankErrorForBlankField() throws Exception {
		ResultActions response = mvc.perform(post("/api/test/form")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"name": "", "count": 1}
						"""));

		response.andExpect(jsonPath("$.fieldErrors", hasSize(1)));
		response.andExpect(jsonPath("$.fieldErrors[0].message").value("Adını yaz."));
	}

	@Test
	@DisplayName("Kurala uymayan sorgu parametresi de VALIDATION_FAILED döner")
	void returnsValidationErrorOfParameter() throws Exception {
		// En çok 5 kabul edilir
		ResultActions response = mvc.perform(get("/api/test/number?value=9"));

		response.andExpect(status().isBadRequest());
		response.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		response.andExpect(jsonPath("$.fieldErrors[0].field").value("value"));
		response.andExpect(jsonPath("$.fieldErrors[0].message").value("Sayı en çok 5 olmalı."));
	}

	// Oturum ve yetki

	@Test
	@DisplayName("Oturumsuz istek 401 ve UNAUTHENTICATED döner (FR-10)")
	void returnsUnauthenticated() throws Exception {
		ResultActions response = mvc.perform(get("/api/unknown"));

		response.andExpect(status().isUnauthorized());
		response.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
		response.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
	}

	@Test
	@DisplayName("Geçersiz anahtarla gelen istek 401 ve UNAUTHENTICATED döner (FR-10)")
	void returnsUnauthenticatedForInvalidToken() throws Exception {
		ResultActions response = mvc.perform(get("/api/health").header("Authorization", "Bearer yanlis-anahtar"));

		response.andExpect(status().isUnauthorized());
		response.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
		response.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
	}

	@Test
	@DisplayName("İzin listesinde olmayan adres, oturum açık olsa da 403 ve ACCESS_DENIED döner (FR-10)")
	void returnsAccessDenied() throws Exception {
		User player = testUsers.create(UserRole.PLAYER);
		String authorization = testUsers.login(player);

		ResultActions response = mvc.perform(get("/api/unknown").header("Authorization", authorization));

		response.andExpect(status().isForbidden());
		response.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
		response.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
	}

	@Test
	@DisplayName("Service'in yetki hatası 403 döner (FR-10)")
	void returnsForbiddenOfService() throws Exception {
		ResultActions response = mvc.perform(get("/api/test/errors/forbidden"));

		response.andExpect(status().isForbidden());
		response.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
	}

	// Kayıt ve iş kuralı

	@Test
	@DisplayName("Bulunamayan kayıt 404 ve NOT_FOUND döner")
	void returnsNotFound() throws Exception {
		ResultActions response = mvc.perform(get("/api/test/errors/not-found"));

		response.andExpect(status().isNotFound());
		response.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
		response.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	@Test
	@DisplayName("İş kuralı engeli 422 döner")
	void returnsBusinessRule() throws Exception {
		ResultActions response = mvc.perform(get("/api/test/errors/business-rule"));

		response.andExpect(status().isUnprocessableContent());
	}

	@Test
	@DisplayName("Veritabanının reddettiği aynı e-posta 409 döner, hata e-posta alanına bağlanır (FR-01)")
	void returnsConflictForSameEmail() throws Exception {
		User player = testUsers.create(UserRole.PLAYER);
		String body = """
				{"email": "%s", "phone": "+905009999999"}
				""".formatted(player.getEmail());

		ResultActions response = mvc.perform(post("/api/test/users")
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));

		response.andExpect(status().isConflict());
		response.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
		response.andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
		response.andExpect(jsonPath("$.fieldErrors", hasSize(1)));
		response.andExpect(jsonPath("$.fieldErrors[0].field").value("email"));
	}

	@Test
	@DisplayName("Telefonsuz oyuncu kaydı çakışma sayılmaz, 500 ve INTERNAL_ERROR döner")
	void returnsInternalErrorForPlayerWithoutPhone() throws Exception {
		// Bu kaydı veritabanının CHECK kısıtı reddeder; service'in eksik kontrolünü gösterir
		ResultActions response = mvc.perform(post("/api/test/users")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email": "telefonsuz@example.com"}
						"""));

		response.andExpect(status().isInternalServerError());
		response.andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
	}

	@Test
	@DisplayName("Çok büyük dosya 413 ve FILE_TOO_LARGE döner")
	void returnsFileTooLarge() throws Exception {
		ResultActions response = mvc.perform(get("/api/test/errors/file-too-large"));

		response.andExpect(status().isContentTooLarge());
		response.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
		response.andExpect(jsonPath("$.code").value("FILE_TOO_LARGE"));
	}

	@Test
	@DisplayName("Beklenmeyen hata 500 ve INTERNAL_ERROR döner, hatanın iç metni cevaba yazılmaz")
	void hidesDetailsOfUnexpectedError() throws Exception {
		// Fırlatılan hatanın metni "gizli ayrıntı"dır
		ResultActions response = mvc.perform(get("/api/test/errors/unexpected"));

		response.andExpect(status().isInternalServerError());
		response.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
		response.andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
		response.andExpect(content().string(not(containsString("gizli"))));
	}

}
