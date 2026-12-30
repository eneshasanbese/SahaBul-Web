package com.sahabul.integration.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.support.TestcontainersConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/** Web arayüzünün dosyaları yerine {@code src/test/resources/web-test} altındaki deneme sayfası kullanılır. */
@Tag("integration")
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "app.web.location=classpath:/web-test/")
@AutoConfigureMockMvc
class WebPageTest {

	@Autowired
	private MockMvc mvc;

	@ParameterizedTest
	@ValueSource(strings = {"/index.html", "/login", "/pitches", "/bookings/5/payment"})
	@DisplayName("Sayfa adresleri giriş yapmadan açılır, hepsinde aynı HTML gelir")
	void opensPages(String address) throws Exception {
		mvc.perform(get(address)).andExpect(status().isOk())
				.andExpect(header().string("Content-Type", containsString("text/html")))
				.andExpect(content().string(containsString("deneme-sayfasi")));
	}

	@Test
	@DisplayName("Ana adres de sayfayı açar")
	void opensHome() throws Exception {
		mvc.perform(get("/")).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
	}

	@Test
	@DisplayName("Sayfa her açılışta yeniden sorulur; yeni yayın hemen görünür")
	void doesNotCachePage() throws Exception {
		mvc.perform(get("/login")).andExpect(header().string("Cache-Control", "no-cache"));
	}

	@Test
	@DisplayName("Derlenmiş dosyalar kendi içeriğiyle gelir ve tarayıcıda uzun süre saklanır")
	void servesAndCachesAssets() throws Exception {
		mvc.perform(get("/assets/app.js")).andExpect(status().isOk())
				.andExpect(content().string(containsString("deneme")))
				.andExpect(header().string("Cache-Control", "max-age=31536000, public, immutable"));
	}

	@ParameterizedTest
	@ValueSource(strings = {"/assets/yok.js", "/yok.png"})
	@DisplayName("Olmayan dosyanın yerine sayfa gelmez, 404 döner")
	void rejectsMissingFiles(String address) throws Exception {
		mvc.perform(get(address)).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	@ParameterizedTest
	@ValueSource(strings = {"/api", "/api/unknown"})
	@DisplayName("İzin listesinde olmayan API adresi sayfa açmaz, kapalı kalır (FR-10)")
	void keepsUnknownApiClosed(String address) throws Exception {
		mvc.perform(get(address)).andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
	}

	@Test
	@DisplayName("Sayfa adreslerine veri gönderilemez (FR-10)")
	void rejectsPostToPage() throws Exception {
		mvc.perform(post("/login")).andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("Sayfa yalnız kendi sunucusundaki kodu çalıştırır")
	void allowsOnlyOwnScripts() throws Exception {
		mvc.perform(get("/login"))
				.andExpect(header().string("Content-Security-Policy", containsString("default-src 'self'")));
	}

}
