package com.sahabul.integration.discovery;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkeyTime;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class PitchVisibilityTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

	@Autowired
	private JdbcTemplate jdbc;

	private Business business;

	private Pitch pitch;

	private String player;

	/** Testlerde "bugün"; hep pazartesidir. */
	private LocalDate monday;

	private LocalDate tuesday;

	/** Saha oyunculara görünür ve bir yorumu vardır. */
	@BeforeEach
	void savePitch() {
		jdbc.execute("TRUNCATE users CASCADE");
		monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		tuesday = monday.plusDays(1);
		clock.set(TurkeyTime.at(monday, 12));
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
		testBusinesses.addReview(pitch, 5);
		player = testUsers.login(testUsers.create(UserRole.PLAYER));
	}

	// Görünme koşulu: her test sahayı bir nedenle gizler, sonra nedeni kaldırır

	@Test
	@DisplayName("Yayında olmayan saha oyunculara görünmez (FR-15)")
	void hidesUnpublishedPitch() throws Exception {
		assertHiddenBy("UPDATE pitches SET is_published = false", "UPDATE pitches SET is_published = true");
	}

	@ParameterizedTest
	@ValueSource(strings = {"weekday_day_price", "weekday_evening_price", "weekend_day_price", "weekend_evening_price",
			"evening_start_hour"})
	@DisplayName("Fiyatlarından biri veya akşam başlangıcı eksik saha oyunculara görünmez (FR-17)")
	void hidesPitchWithoutPrice(String column) throws Exception {
		assertHiddenBy("UPDATE pitches SET " + column + " = NULL", "UPDATE pitches SET " + column + " = 20");
	}

	@Test
	@DisplayName("İşletmesi onaylı olmayan saha oyunculara görünmez (FR-12)")
	void hidesPitchOfUnapprovedBusiness() throws Exception {
		assertHiddenBy("UPDATE businesses SET status = 'PENDING', decided_at = NULL",
				"UPDATE businesses SET status = 'APPROVED', decided_at = now()");
	}

	@Test
	@DisplayName("Sahibi askıda olan saha oyunculara görünmez (FR-70)")
	void hidesPitchOfSuspendedOwner() throws Exception {
		assertHiddenBy("UPDATE users SET suspended_at = now() WHERE role = 'OWNER'",
				"UPDATE users SET suspended_at = NULL");
	}

	@Test
	@DisplayName("Çalışma saati girilmemiş saha görünür, saatli aramada çıkmaz (FR-16)")
	void showsPitchWithoutHours() throws Exception {
		jdbc.update("DELETE FROM pitch_working_hours");

		assertSearchCount("", 1);
		assertSearchCount(slotFilter(), 0);
		mvc.perform(get("/api/pitches/" + pitch.getId())).andExpect(status().isOk());
	}

	// Yetki

	@Test
	@DisplayName("Olmayan saha 404 alır (FR-09)")
	void rejectsUnknownPitch() throws Exception {
		for (String part : List.of("", "/slots", "/reviews")) {
			mvc.perform(get("/api/pitches/0" + part)).andExpect(status().isNotFound());
		}
		mvc.perform(put("/api/favorites/0").header("Authorization", player)).andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("Görünmeyen sahanın yorumlarını yalnız kendi sahibi ve çalışanı görür (FR-46)")
	void showsReviewsToOwnBusiness() throws Exception {
		jdbc.update("UPDATE pitches SET is_published = false");
		Business otherBusiness = testBusinesses.create();

		reviews(business.getOwner()).andExpect(status().isOk())
				.andExpect(jsonPath("$.reviews.items", hasSize(1)));
		reviews(testBusinesses.hire(business)).andExpect(status().isOk());

		reviews(otherBusiness.getOwner()).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
		reviews(testUsers.create(UserRole.ADMIN)).andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("Sahip askıdayken çalışan yorumları göremez (FR-70)")
	void hidesReviewsFromEmployeeOfSuspendedOwner() throws Exception {
		User employee = testBusinesses.hire(business);
		jdbc.update("UPDATE users SET suspended_at = now() WHERE role = 'OWNER'");

		reviews(employee).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("OWNER_SUSPENDED"));
	}

	@Test
	@DisplayName("Görünen sahayı ve yorumlarını giriş yapmış her rol görür (FR-09)")
	void showsPitchToEveryRole() throws Exception {
		for (UserRole role : UserRole.values()) {
			User user = testUsers.create(role);

			mvc.perform(get("/api/pitches/" + pitch.getId()).header("Authorization", testUsers.login(user)))
					.andExpect(status().isOk());
			reviews(user).andExpect(status().isOk());
		}
	}

	@Test
	@DisplayName("Geçersiz oturum anahtarı herkese açık adreste de 401 alır (FR-10)")
	void rejectsInvalidSession() throws Exception {
		mvc.perform(get("/api/pitches").header("Authorization", "Bearer yok")).andExpect(status().isUnauthorized());
	}

	// Yardımcılar

	private void assertHiddenBy(String hide, String show) throws Exception {
		jdbc.update(hide);
		assertSearchCount("", 0);
		assertSearchCount(slotFilter(), 0);
		for (String part : List.of("", "/slots", "/reviews")) {
			mvc.perform(get("/api/pitches/" + pitch.getId() + part)).andExpect(status().isNotFound())
					.andExpect(jsonPath("$.code").value("NOT_FOUND"));
		}
		mvc.perform(put("/api/favorites/" + pitch.getId()).header("Authorization", player))
				.andExpect(status().isNotFound());

		jdbc.update(show);
		assertSearchCount("", 1);
		assertSearchCount(slotFilter(), 1);
		mvc.perform(get("/api/pitches/" + pitch.getId())).andExpect(status().isOk());
	}

	private void assertSearchCount(String query, int count) throws Exception {
		mvc.perform(get("/api/pitches?" + query)).andExpect(status().isOk())
				.andExpect(jsonPath("$.items", hasSize(count)));
	}

	/** Salı 20:00; saha o saatte açık ve boştur. */
	private String slotFilter() {
		Long provinceId = jdbc.queryForObject("SELECT province_id FROM districts WHERE id = ?", Long.class,
				business.getDistrict().getId());
		return "provinceId=" + provinceId + "&date=" + tuesday + "&hour=20";
	}

	private ResultActions reviews(User user) throws Exception {
		return mvc.perform(get("/api/pitches/" + pitch.getId() + "/reviews")
				.header("Authorization", testUsers.login(user)));
	}

}
