package com.sahabul.integration.dto;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** /api/test/page, isteğin sayfa bilgisini okuyup geri döndüren test adresidir. */
@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestControllerImpl.class, TestAccessRules.class})
@SpringBootTest
@AutoConfigureMockMvc
class PageQueryTest {

	@Autowired
	private MockMvc mvc;

	@Test
	@DisplayName("Sayfa bilgisi verilmezse ilk sayfa ve 20 kayıt istenir")
	void usesDefaults() throws Exception {
		ResultActions response = mvc.perform(get("/api/test/page"));

		response.andExpect(status().isOk());
		response.andExpect(jsonPath("$.page").value(0));
		response.andExpect(jsonPath("$.size").value(20));
	}

	@Test
	@DisplayName("Verilen sayfa ve boyut kullanılır; 50 kayıt izin verilen en büyük boyuttur")
	void usesGivenValues() throws Exception {
		ResultActions response = mvc.perform(get("/api/test/page?page=3&size=50"));

		response.andExpect(status().isOk());
		response.andExpect(jsonPath("$.page").value(3));
		response.andExpect(jsonPath("$.size").value(50));
	}

	@Test
	@DisplayName("Bir sayfada 50'den çok kayıt istenemez")
	void rejectsTooLargeSize() throws Exception {
		ResultActions response = mvc.perform(get("/api/test/page?size=51"));

		response.andExpect(status().isBadRequest());
		response.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		response.andExpect(jsonPath("$.fieldErrors[0].field").value("size"));
	}

	@Test
	@DisplayName("Sayfa boyutu 0 olamaz")
	void rejectsZeroSize() throws Exception {
		ResultActions response = mvc.perform(get("/api/test/page?size=0"));

		response.andExpect(status().isBadRequest());
		response.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		response.andExpect(jsonPath("$.fieldErrors[0].field").value("size"));
	}

	@Test
	@DisplayName("Sayfa numarası eksi olamaz")
	void rejectsNegativePage() throws Exception {
		ResultActions response = mvc.perform(get("/api/test/page?page=-1"));

		response.andExpect(status().isBadRequest());
		response.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		response.andExpect(jsonPath("$.fieldErrors[0].field").value("page"));
	}

}
