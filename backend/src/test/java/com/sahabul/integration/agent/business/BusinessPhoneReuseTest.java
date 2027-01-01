package com.sahabul.integration.agent.business;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.BusinessRepository;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class BusinessPhoneReuseTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private BusinessRepository businessRepository;

	@Autowired
	private JdbcTemplate jdbc;

	private User owner;
	private String authorization;

	private User otherOwner;
	private String otherAuthorization;

	private Long kadikoyId;

	@BeforeEach
	void setUp() {
		jdbc.execute("TRUNCATE users CASCADE");
		clock.reset();
		owner = testUsers.create(UserRole.OWNER);
		authorization = testUsers.login(owner);
		otherOwner = testUsers.create(UserRole.OWNER);
		otherAuthorization = testUsers.login(otherOwner);
		kadikoyId = jdbc.queryForObject("SELECT id FROM districts WHERE name = 'Kadıköy'", Long.class);
	}

	@Test
	@DisplayName("Farklı iki işletme sahibi aynı telefon numarasıyla başarılı bir şekilde başvuru yapabilir (FR-11)")
	void allowsPhoneReuseAcrossDifferentBusinesses() throws Exception {
		String body1 = "{\"name\":\"Merkez Halı Saha\",\"phone\":\"+902160000000\",\"districtId\":%d,\"address\":\"Örnek Mah. 1. Sok. No: 1\",\"taxNumber\":\"1234567890\"}".formatted(kadikoyId);
		String body2 = "{\"name\":\"Yeni Halı Saha\",\"phone\":\"+902160000000\",\"districtId\":%d,\"address\":\"Örnek Mah. 2. Sok. No: 2\",\"taxNumber\":\"9876543210\"}".formatted(kadikoyId);

		ResultActions response1 = mvc.perform(put("/api/business/application")
				.header("Authorization", authorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body1));

		response1.andExpect(status().isOk());
		response1.andExpect(jsonPath("$.phone").value("+902160000000"));

		ResultActions response2 = mvc.perform(put("/api/business/application")
				.header("Authorization", otherAuthorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body2));

		response2.andExpect(status().isOk());
		response2.andExpect(jsonPath("$.phone").value("+902160000000"));

		assertThat(businessRepository.count()).isEqualTo(2);
	}

}
