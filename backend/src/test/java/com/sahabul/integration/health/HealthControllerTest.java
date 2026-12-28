package com.sahabul.integration.health;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

@Tag("integration")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class HealthControllerTest {

	/** Gerçek bir sunucu açmadan API'ye istek gönderir. */
	@Autowired
	private MockMvc mvc;

	@Test
	@DisplayName("Sağlık adresi oturum açmadan UP cevabı verir")
	void healthIsOpenWithoutSession() throws Exception {
		String address = "/api/health";

		ResultActions response = mvc.perform(get(address));

		response.andExpect(status().isOk());
		response.andExpect(jsonPath("$.status").value("UP"));
	}

	@Test
	@DisplayName("Diğer adresler oturum açmadan 401 döner")
	void otherAddressesNeedSession() throws Exception {
		String address = "/api/unknown";

		ResultActions response = mvc.perform(get(address));

		response.andExpect(status().isUnauthorized());
	}

}
