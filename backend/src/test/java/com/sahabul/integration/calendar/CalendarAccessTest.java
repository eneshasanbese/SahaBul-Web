package com.sahabul.integration.calendar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.User;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.BookingRepository;
import com.sahabul.repository.SlotClosureRepository;
import com.sahabul.repository.UserRepository;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkeyTime;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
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
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class CalendarAccessTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private SlotClosureRepository slotClosureRepository;

	@Autowired
	private BookingRepository bookingRepository;

	@Autowired
	private JdbcTemplate jdbc;

	private Business business;

	private Pitch pitch;

	private String owner;

	/** Testlerde "bugün"; hep pazartesidir. */
	private LocalDate monday;

	private LocalDate tuesday;

	/** Her test pazartesi öğlen başlar. Saha yayındadır ve her gün 10:00-00:00 açıktır. */
	@BeforeEach
	void savePitch() {
		jdbc.execute("TRUNCATE users CASCADE");
		monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		tuesday = monday.plusDays(1);
		clock.set(TurkeyTime.at(monday, 12));
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
		owner = testUsers.login(business.getOwner());
	}

	// Sahip ve çalışan

	@Test
	@DisplayName("Sahip ve çalışan takvimi görür; saat kapatır, açar ve telefon rezervasyonu girer (FR-20, FR-30)")
	void allowsBusiness() throws Exception {
		String employee = testUsers.login(testBusinesses.hire(business));

		assertAllowed(owner);
		assertAllowed(employee);
	}

	@Test
	@DisplayName("Başka işletmenin sahibi ve çalışanı takvimi göremez ve değiştiremez (FR-10)")
	void rejectsOtherBusiness() throws Exception {
		Business otherBusiness = testBusinesses.create();
		String otherOwner = testUsers.login(otherBusiness.getOwner());
		String otherEmployee = testUsers.login(testBusinesses.hire(otherBusiness));

		assertForbidden(day(otherOwner), "ACCESS_DENIED");
		assertForbidden(day(otherEmployee), "ACCESS_DENIED");
		assertChangesForbidden(otherOwner, "ACCESS_DENIED");
		assertChangesForbidden(otherEmployee, "ACCESS_DENIED");
	}

	@Test
	@DisplayName("Olmayan saha 404 alır (FR-30)")
	void rejectsUnknownPitch() throws Exception {
		jdbc.update("DELETE FROM pitch_working_hours");
		jdbc.update("DELETE FROM pitches");

		day(owner).andExpect(status().isNotFound());
		day(testUsers.login(testUsers.create(UserRole.ADMIN))).andExpect(status().isNotFound());
		close(owner).andExpect(status().isNotFound());
		reopen(owner, 1L).andExpect(status().isNotFound());
		book(owner).andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("İşletmesi onaylanmamış sahip takvimi göremez ve değiştiremez (FR-11)")
	void rejectsUnapprovedOwner() throws Exception {
		String pendingOwner = testUsers.login(testBusinesses.create(BusinessStatus.PENDING).getOwner());

		assertForbidden(calendar(pendingOwner), "BUSINESS_NOT_APPROVED");
		assertForbidden(day(pendingOwner), "BUSINESS_NOT_APPROVED");
		assertChangesForbidden(pendingOwner, "BUSINESS_NOT_APPROVED");
	}

	@Test
	@DisplayName("Süren işi olmayan çalışan takvimi göremez (FR-10)")
	void rejectsEmployeeWithoutJob() throws Exception {
		String employee = testUsers.login(testUsers.create(UserRole.EMPLOYEE));

		assertForbidden(calendar(employee), "ACCESS_DENIED");
		assertForbidden(day(employee), "ACCESS_DENIED");
	}

	@Test
	@DisplayName("Sahip askıdayken çalışan takvimi görür ama değiştiremez (FR-70)")
	void letsEmployeeOfSuspendedOwnerRead() throws Exception {
		String employee = testUsers.login(testBusinesses.hire(business));
		User suspendedOwner = business.getOwner();
		suspendedOwner.setSuspendedAt(Instant.now());
		userRepository.save(suspendedOwner);

		calendar(employee).andExpect(status().isOk()).andExpect(jsonPath("$.ownerSuspended").value(true));
		day(employee).andExpect(status().isOk());
		assertChangesForbidden(employee, "OWNER_SUSPENDED");
	}

	// Yönetici

	@Test
	@DisplayName("Yönetici her işletmenin takvimini görür ama değiştiremez (FR-69)")
	void letsAdminRead() throws Exception {
		String admin = testUsers.login(testUsers.create(UserRole.ADMIN));

		adminCalendar(admin, business.getId()).andExpect(status().isOk())
				.andExpect(jsonPath("$.businessName").value("Örnek Halı Saha"))
				.andExpect(jsonPath("$.pitches[*].id", contains(pitch.getId().intValue())));
		day(admin).andExpect(status().isOk());
		assertForbidden(calendar(admin), "ACCESS_DENIED");
		assertChangesForbidden(admin, "ACCESS_DENIED");
	}

	@Test
	@DisplayName("Yönetici olmayan işletmenin takviminde 404 alır (FR-69)")
	void rejectsUnknownBusiness() throws Exception {
		adminCalendar(testUsers.login(testUsers.create(UserRole.ADMIN)), 0L).andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("Sahip ve çalışan yöneticinin takvim adresini kullanamaz (FR-10)")
	void rejectsBusinessOnAdminAddress() throws Exception {
		assertForbidden(adminCalendar(owner, business.getId()), "ACCESS_DENIED");
		assertForbidden(adminCalendar(testUsers.login(testBusinesses.hire(business)), business.getId()),
				"ACCESS_DENIED");
	}

	// Oyuncu ve girişsiz kişi

	@Test
	@DisplayName("Oyuncu takvim adreslerini kullanamaz (FR-10, FR-69)")
	void rejectsPlayer() throws Exception {
		String player = testUsers.login(testUsers.create(UserRole.PLAYER));

		assertForbidden(calendar(player), "ACCESS_DENIED");
		assertForbidden(adminCalendar(player, business.getId()), "ACCESS_DENIED");
		assertForbidden(day(player), "ACCESS_DENIED");
		assertChangesForbidden(player, "ACCESS_DENIED");
	}

	@Test
	@DisplayName("Giriş yapmamış kişi takvim adreslerini kullanamaz (FR-10)")
	void needsLogin() throws Exception {
		String nobody = "Bearer yok";

		calendar(nobody).andExpect(status().isUnauthorized());
		adminCalendar(nobody, business.getId()).andExpect(status().isUnauthorized());
		day(nobody).andExpect(status().isUnauthorized());
		close(nobody).andExpect(status().isUnauthorized());
		reopen(nobody, 1L).andExpect(status().isUnauthorized());
		book(nobody).andExpect(status().isUnauthorized());
	}

	// Yardımcılar: istekler

	private ResultActions calendar(String authorization) throws Exception {
		return mvc.perform(get("/api/business/calendar").header("Authorization", authorization));
	}

	private ResultActions adminCalendar(String authorization, Long businessId) throws Exception {
		return mvc.perform(get("/api/admin/businesses/" + businessId + "/calendar")
				.header("Authorization", authorization));
	}

	private ResultActions day(String authorization) throws Exception {
		return mvc.perform(get("/api/pitches/" + pitch.getId() + "/calendar").header("Authorization", authorization));
	}

	private ResultActions close(String authorization) throws Exception {
		return mvc.perform(post("/api/business/pitches/" + pitch.getId() + "/closures")
				.header("Authorization", authorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"startsAt\": \"" + TurkeyTime.at(tuesday, 20) + "\", \"hourCount\": 1}"));
	}

	private ResultActions reopen(String authorization, Long closureId) throws Exception {
		return mvc.perform(delete("/api/business/pitches/" + pitch.getId() + "/closures/" + closureId)
				.header("Authorization", authorization));
	}

	private ResultActions book(String authorization) throws Exception {
		return mvc.perform(post("/api/business/pitches/" + pitch.getId() + "/phone-bookings")
				.header("Authorization", authorization)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"startsAt": "%s", "customerName": "Örnek Müşteri", "customerPhone": "+905550000009"}"""
						.formatted(TurkeyTime.at(tuesday, 20))));
	}

	// Yardımcılar: kontroller

	/** Kapattığı saati açar, sonra aynı saate rezervasyon girer; kayıtları siler ki yeniden çağrılabilsin. */
	private void assertAllowed(String authorization) throws Exception {
		calendar(authorization).andExpect(status().isOk());
		day(authorization).andExpect(status().isOk());
		close(authorization).andExpect(status().isNoContent());
		reopen(authorization, slotClosureRepository.findAll().getFirst().getId()).andExpect(status().isNoContent());
		book(authorization).andExpect(status().isCreated());
		bookingRepository.deleteAll();
	}

	private void assertForbidden(ResultActions response, String code) throws Exception {
		response.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(code));
	}

	private void assertChangesForbidden(String authorization, String code) throws Exception {
		Long closureId = testBusinesses.addClosure(pitch, TurkeyTime.at(tuesday, 21)).getId();

		assertForbidden(close(authorization), code);
		assertForbidden(reopen(authorization, closureId), code);
		assertForbidden(book(authorization), code);

		assertThat(slotClosureRepository.count()).isEqualTo(1);
		assertThat(bookingRepository.count()).isZero();
		slotClosureRepository.deleteAll();
	}

}
