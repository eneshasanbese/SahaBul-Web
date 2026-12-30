package com.sahabul.integration.report;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.User;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkeyTime;
import java.net.URI;
import java.time.DayOfWeek;
import java.time.Duration;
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
class ReportAccessTest {

	private static final String LAST_WEEK = "from=2026-12-21&to=2026-12-27";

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

	private LocalDate monday;

	/** Her test pazartesi 12:00'de başlar. Saha yayındadır ve her gün 10:00-00:00 açıktır. */
	@BeforeEach
	void savePitch() {
		jdbc.execute("TRUNCATE users CASCADE");
		monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		clock.set(TurkeyTime.at(monday, 12));
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
	}

	// Yetki

	@Test
	@DisplayName("Raporu yalnız sahip görür; çalışan, oyuncu ve yönetici 403, girişsiz istek 401 alır (FR-10)")
	void allowsOnlyOwner() throws Exception {
		report(business.getOwner(), LAST_WEEK).andExpect(status().isOk());

		for (User user : List.of(testBusinesses.hire(business), testUsers.create(UserRole.PLAYER),
				testUsers.create(UserRole.ADMIN))) {
			report(user, LAST_WEEK).andExpect(status().isForbidden())
					.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
		}
		mvc.perform(get("/api/business/report?" + LAST_WEEK)).andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("Başvurusu bekleyen veya hiç başvurmamış sahip rapor göremez (FR-12)")
	void rejectsOwnerWithoutApproval() throws Exception {
		User pendingOwner = testBusinesses.create(BusinessStatus.PENDING).getOwner();

		for (User owner : List.of(pendingOwner, testUsers.create(UserRole.OWNER))) {
			report(owner, LAST_WEEK).andExpect(status().isForbidden())
					.andExpect(jsonPath("$.code").value("BUSINESS_NOT_APPROVED"));
		}
	}

	@Test
	@DisplayName("Başka işletmenin sahası 403, olmayan saha 404 alır (FR-10)")
	void checksPitch() throws Exception {
		Pitch otherPitch = testBusinesses.addPublishedPitch(testBusinesses.create());

		report(business.getOwner(), LAST_WEEK + "&pitchId=" + pitch.getId()).andExpect(status().isOk());
		report(business.getOwner(), LAST_WEEK + "&pitchId=" + otherPitch.getId()).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
		report(business.getOwner(), LAST_WEEK + "&pitchId=0").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	// İstek alanları

	@Test
	@DisplayName("İki tarih de zorunludur; eksik olanın mesajı döner (FR-59)")
	void needsBothDates() throws Exception {
		report(business.getOwner(), "").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.fieldErrors[*].field", containsInAnyOrder("from", "to")));
		report(business.getOwner(), "to=2026-12-27").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors[*].field", contains("from")))
				.andExpect(jsonPath("$.fieldErrors[*].message", contains("Başlangıç tarihini seç.")));
		report(business.getOwner(), "from=2026-12-21").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors[*].field", contains("to")))
				.andExpect(jsonPath("$.fieldErrors[*].message", contains("Bitiş tarihini seç.")));
	}

	@Test
	@DisplayName("Bitiş başlangıçtan önce olamaz, aynı gün olabilir (FR-59)")
	void checksDateOrder() throws Exception {
		report(business.getOwner(), "from=2026-12-21&to=2026-12-20").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.fieldErrors[*].message",
						contains("Bitiş tarihi başlangıçtan önce olamaz.")));
		report(business.getOwner(), "from=2026-12-21&to=2026-12-21").andExpect(status().isOk())
				.andExpect(jsonPath("$.openHours").value(14));
	}

	@Test
	@DisplayName("Tarih olmayan değer geçersiz istektir")
	void rejectsUnreadableDate() throws Exception {
		report(business.getOwner(), "from=abc&to=2026-12-27").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
	}

	@Test
	@DisplayName("Yazılabilecek en geniş aralık birkaç saniyede hesaplanır (FR-59)")
	void acceptsWidestRange() throws Exception {
		// Saha dün açıldı: dün 14, bugün 10, 11 ve 12 saatleri başlamıştır
		jdbc.update("UPDATE pitch_working_hours SET valid_from = ?", monday.minusDays(1));

		assertTimeoutPreemptively(Duration.ofSeconds(5), () -> report(business.getOwner(),
				"from=-999999999-01-01&to=%2B999999999-12-31").andExpect(status().isOk())
				.andExpect(jsonPath("$.openHours").value(17)));
	}

	@ParameterizedTest
	@ValueSource(strings = {"from=-999999999-01-01&to=-999999999-01-01",
			"from=%2B999999999-12-31&to=%2B999999999-12-31"})
	@DisplayName("Çok eski veya çok ileri aralığın raporu boştur (FR-59)")
	void acceptsFarRange(String query) throws Exception {
		report(business.getOwner(), query).andExpect(status().isOk())
				.andExpect(jsonPath("$.openHours").value(0))
				.andExpect(jsonPath("$.occupancyPercent").isEmpty());
	}

	// Yardımcılar

	/** Adres olduğu gibi gönderilir; içindeki "%2B" yeniden kodlanmaz. */
	private ResultActions report(User user, String query) throws Exception {
		return mvc.perform(get(URI.create("/api/business/report?" + query))
				.header("Authorization", testUsers.login(user)));
	}

}
