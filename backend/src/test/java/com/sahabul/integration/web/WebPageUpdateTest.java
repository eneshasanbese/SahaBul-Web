package com.sahabul.integration.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.support.TestcontainersConfiguration;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** Siteyi daha önce açmış tarayıcı, yeni yayından sonra eski sayfada kalmamalıdır. */
@Tag("integration")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class WebPageUpdateTest {

	/** Yayındaki imajda bütün dosyaların tarihi budur; yeni yayında da değişmez. */
	private static final String FILE_DATE = "Fri, 01 Feb 1980 00:00:00 GMT";

	@TempDir
	static Path pages;

	@Autowired
	private MockMvc mvc;

	@DynamicPropertySource
	static void useTemporaryPages(DynamicPropertyRegistry registry) {
		registry.add("app.web.location", () -> pages.toUri().toString());
	}

	@BeforeEach
	void publishFirstPage() throws IOException {
		publish("eski sayfa");
	}

	@Test
	@DisplayName("Sayfa ETag ile gelir, dosyanın tarihi gönderilmez")
	void sendsEtagWithoutDate() throws Exception {
		mvc.perform(get("/login")).andExpect(status().isOk())
				.andExpect(header().exists("ETag"))
				.andExpect(header().doesNotExist("Last-Modified"));
	}

	@Test
	@DisplayName("Sayfa değişmediyse aynı ETag ile gelen istek 304 alır")
	void doesNotSendSamePageAgain() throws Exception {
		mvc.perform(get("/login").header("If-None-Match", currentEtag()))
				.andExpect(status().isNotModified())
				.andExpect(content().string(""));
	}

	@Test
	@DisplayName("Yeni yayından sonra eski ETag ile gelen istek yeni sayfayı alır")
	void sendsNewPageForOldEtag() throws Exception {
		String oldEtag = currentEtag();

		publish("yeni sayfa");

		mvc.perform(get("/login").header("If-None-Match", oldEtag))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("yeni sayfa")));
	}

	@Test
	@DisplayName("Elinde yalnız dosyanın eski tarihi olan tarayıcı yeni sayfayı alır")
	void sendsNewPageForOldDate() throws Exception {
		publish("yeni sayfa");

		mvc.perform(get("/login").header("If-Modified-Since", FILE_DATE))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("yeni sayfa")));
	}

	/** Sayfanın içeriğini değiştirir; tarihi yayındaki gibi hep aynı kalır. */
	private void publish(String text) throws IOException {
		Path page = pages.resolve("index.html");
		Files.writeString(page, "<html><body>" + text + "</body></html>");
		Files.setLastModifiedTime(page, FileTime.from(Instant.parse("1980-02-01T00:00:00Z")));
	}

	private String currentEtag() throws Exception {
		return mvc.perform(get("/login")).andReturn().getResponse().getHeader("ETag");
	}

}
