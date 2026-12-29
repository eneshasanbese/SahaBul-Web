package com.sahabul.integration.business;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sahabul.enums.UserRole;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** İller ve ilçeler veritabanında hazırdır, Flyway yükler. */
@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class ProvinceTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Test
	@DisplayName("Giriş yapmamış kişi 81 ili ve 973 ilçeyi görür (FR-11)")
	void listsAllProvincesAndDistricts() throws Exception {
		ResultActions response = mvc.perform(get("/api/provinces"));

		response.andExpect(status().isOk());
		response.andExpect(jsonPath("$", hasSize(81)));
		response.andExpect(jsonPath("$[*].districts[*]", hasSize(973)));
	}

	@Test
	@DisplayName("İlin ve ilçenin kimliği ile adı döner (FR-11)")
	void returnsIdsAndNames() throws Exception {
		ResultActions response = mvc.perform(get("/api/provinces"));

		response.andExpect(jsonPath("$[0].id").value(1));
		response.andExpect(jsonPath("$[0].name").value("Adana"));
		response.andExpect(jsonPath("$[0].districts[0].id").isNumber());
		response.andExpect(jsonPath("$[0].districts[0].name").value("Aladağ"));
	}

	@Test
	@DisplayName("Her ilçe kendi ilinin altında durur (FR-11)")
	void groupsDistrictsByProvince() throws Exception {
		ResultActions response = mvc.perform(get("/api/provinces"));

		response.andExpect(jsonPath("$[?(@.name == 'İstanbul')].districts[*]", hasSize(39)));
		response.andExpect(jsonPath("$[?(@.name == 'İstanbul')].districts[*].name", hasItem("Kadıköy")));
		response.andExpect(jsonPath("$[?(@.name == 'Ankara')].districts[*]", hasSize(25)));
		response.andExpect(jsonPath("$[?(@.name == 'Ankara')].districts[*].name", hasItem("Çankaya")));
	}

	@Test
	@DisplayName("İller ve ilçeler Türk alfabesiyle sıralanır (FR-11)")
	void sortsByTurkishAlphabet() throws Exception {
		String body = mvc.perform(get("/api/provinces")).andReturn().getResponse().getContentAsString();
		List<String> provinces = JsonPath.read(body, "$[*].name");
		List<String> ankaraDistricts = JsonPath.read(body, "$[?(@.name == 'Ankara')].districts[*].name");

		// containsSequence, araya başka ad girmesine izin vermez
		assertThat(provinces).containsSequence("Bursa", "Çanakkale");
		assertThat(provinces).containsSequence("Isparta", "İstanbul");
		assertThat(ankaraDistricts).containsSequence("Beypazarı", "Çamlıdere", "Çankaya", "Çubuk", "Elmadağ");
	}

	@Test
	@DisplayName("Bütün liste veritabanından tek sorguyla okunur")
	void readsWithOneQuery() throws Exception {
		Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		statistics.clear();

		mvc.perform(get("/api/provinces"));

		assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
	}

	@ParameterizedTest
	@EnumSource(UserRole.class)
	@DisplayName("Giriş yapan her rol il ve ilçe listesini görür (FR-10)")
	void acceptsAllRoles(UserRole role) throws Exception {
		String authorization = testUsers.login(testUsers.create(role));

		mvc.perform(get("/api/provinces").header("Authorization", authorization)).andExpect(status().isOk());
	}

}
