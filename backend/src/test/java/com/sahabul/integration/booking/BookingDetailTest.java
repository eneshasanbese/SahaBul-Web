package com.sahabul.integration.booking;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.District;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkeyTime;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class BookingDetailTest {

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

	/** Pazartesi 20:00'deki rezervasyon. */
	private Booking booking;

	private User player;

	private User employee;

	/** Testlerde "bugün"; hep pazartesidir. */
	private LocalDate monday;

	/** Her test pazartesi öğlen başlar. */
	@BeforeEach
	void saveBooking() {
		jdbc.execute("TRUNCATE users CASCADE");
		monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		clock.set(slot(12));
		business = testBusinesses.create();
		employee = testBusinesses.hire(business);
		pitch = testBusinesses.addPublishedPitch(business);
		booking = testBusinesses.addBooking(pitch, slot(20));
		player = booking.getPlayer();
	}

	// Oyuncunun gördüğü

	@Test
	@DisplayName("Oyuncu rezervasyonunu sahanın adresiyle görür, müşteri bilgisi ona gelmez (FR-23, FR-31)")
	void showsBookingToPlayer() throws Exception {
		District district = business.getDistrict();
		String provinceName = jdbc.queryForObject("""
				SELECT p.name FROM provinces p JOIN districts d ON d.province_id = p.id WHERE d.id = ?""", String.class,
				district.getId());

		detail(player, booking).andExpect(status().isOk()).andExpect(content().json("""
				{"id": %d, "status": "CONFIRMED", "source": "APP", "startsAt": "%s", "price": 1500, "pitchId": %d,
				 "businessName": "Örnek Halı Saha", "pitchName": "A Sahası", "districtName": "%s",
				 "provinceName": "%s", "address": "Örnek Mah. 1. Sok. No: 1", "started": false, "ended": false,
				 "cancellable": true, "customer": null, "cancellation": null, "refund": null,
				 "review": null, "reviewable": false, "ad": null, "adAllowed": true}"""
				.formatted(booking.getId(), slot(20), pitch.getId(), district.getName(), provinceName),
				JsonCompareMode.STRICT));
	}

	@Test
	@DisplayName("Oyuncu iptal edenin adını değil, yalnız rolünü ve gerekçesini görür (FR-31)")
	void hidesCancellerNameFromPlayer() throws Exception {
		cancelByEmployee(booking);

		detail(player, booking).andExpect(jsonPath("$.status").value("CANCELLED"))
				.andExpect(jsonPath("$.cancellable").value(false))
				.andExpect(jsonPath("$.cancellation.role").value("EMPLOYEE"))
				.andExpect(jsonPath("$.cancellation.reason").value("Zemin bakımı"))
				.andExpect(jsonPath("$.cancellation.cancelledAt").isNotEmpty())
				.andExpect(jsonPath("$.cancellation.name").isEmpty());
	}

	@Test
	@DisplayName("Sahası sonradan yayından kalkan rezervasyonun ayrıntısı açılır (FR-31)")
	void showsBookingOfHiddenPitch() throws Exception {
		jdbc.update("UPDATE pitches SET is_published = false");

		detail(player, booking).andExpect(status().isOk());
	}

	// İşletmenin ve yöneticinin gördüğü

	@Test
	@DisplayName("Sahip, çalışan ve yönetici müşterinin güncel adını ve telefonunu görür (FR-30, FR-69)")
	void showsCustomerToStaff() throws Exception {
		jdbc.update("UPDATE users SET full_name = 'Yeni Ad', phone = '+905550000009' WHERE id = ?", player.getId());

		for (User user : staff()) {
			String customer = """
					{"customer": {"fullName": "Yeni Ad", "phone": "+905550000009", "enteredByName": null}}""";
			detail(user, booking).andExpect(status().isOk()).andExpect(content().json(customer))
					.andExpect(jsonPath("$.customer.email").doesNotExist());
		}
	}

	@Test
	@DisplayName("Telefon rezervasyonunda girilen müşteri ve rezervasyonu girenin adı görünür (FR-30)")
	void showsPhoneBooking() throws Exception {
		Booking phoneBooking = testBusinesses.addPhoneBooking(pitch, slot(21));

		detail(employee, phoneBooking).andExpect(status().isOk())
				.andExpect(jsonPath("$.source").value("PHONE"))
				.andExpect(jsonPath("$.customer.fullName").value("Örnek Müşteri"))
				.andExpect(jsonPath("$.customer.phone").value("+905000000000"))
				.andExpect(jsonPath("$.customer.enteredByName").value(business.getOwner().getFullName()));
	}

	@Test
	@DisplayName("İşletme ve yönetici, iptal edenin adını görür; iade bilgisi onlara gelmez (FR-42, FR-69)")
	void showsCancellerNameToStaff() throws Exception {
		cancelByEmployee(booking);

		for (User user : staff()) {
			detail(user, booking).andExpect(jsonPath("$.cancellation.name").value(employee.getFullName()))
					.andExpect(jsonPath("$.cancellation.reason").value("Zemin bakımı"))
					.andExpect(jsonPath("$.refund").isEmpty());
		}
	}

	// Maçın durumu

	@Test
	@DisplayName("Maça 2 saat kala oyuncu iptal edemez, işletme eder (FR-41, FR-42)")
	void playerLosesCancellationFirst() throws Exception {
		clock.set(slot(18));

		detail(player, booking).andExpect(jsonPath("$.cancellable").value(false));
		detail(employee, booking).andExpect(jsonPath("$.cancellable").value(true));
	}

	@Test
	@DisplayName("Başlamış maçı kimse iptal edemez; maç 1 saat sonra biter (FR-42)")
	void tellsMatchProgress() throws Exception {
		assertProgress(slot(20).minusSeconds(60), false, false);
		assertProgress(slot(20), true, false);
		assertProgress(slot(21).minusSeconds(60), true, false);
		assertProgress(slot(21), true, true);

		clock.set(slot(20));
		detail(player, booking).andExpect(jsonPath("$.cancellable").value(false));
		detail(employee, booking).andExpect(jsonPath("$.cancellable").value(false));
	}

	// Yetki

	@Test
	@DisplayName("Başka oyuncunun ve telefonla girilen rezervasyon oyuncuya 404'tür (FR-10)")
	void hidesBookingFromOtherPlayer() throws Exception {
		Booking phoneBooking = testBusinesses.addPhoneBooking(pitch, slot(21));

		detail(testUsers.create(UserRole.PLAYER), booking).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
		detail(player, phoneBooking).andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("Başka işletmenin sahibi ve çalışanı 403, girişsiz istek 401 alır (FR-10)")
	void rejectsOtherBusiness() throws Exception {
		Business otherBusiness = testBusinesses.create();

		detail(otherBusiness.getOwner(), booking).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
		detail(testBusinesses.hire(otherBusiness), booking).andExpect(status().isForbidden());
		mvc.perform(get("/api/bookings/" + booking.getId())).andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("Ayrılmış ve süresi dolmuş saat rezervasyon değildir, bütün rollere 404'tür (FR-31)")
	void hidesUnconfirmedBooking() throws Exception {
		for (String status : List.of("HELD", "EXPIRED")) {
			jdbc.update("UPDATE bookings SET status = ?", status);

			detail(player, booking).andExpect(status().isNotFound());
			for (User user : staff()) {
				detail(user, booking).andExpect(status().isNotFound());
			}
		}
	}

	@Test
	@DisplayName("Sahibi askıdaki çalışan rezervasyonu görür (FR-70)")
	void showsBookingWhenOwnerIsSuspended() throws Exception {
		jdbc.update("UPDATE users SET suspended_at = now() WHERE id = ?", business.getOwner().getId());

		detail(employee, booking).andExpect(status().isOk());
	}

	// Yardımcılar

	private ResultActions detail(User user, Booking booking) throws Exception {
		return mvc.perform(get("/api/bookings/" + booking.getId()).header("Authorization", testUsers.login(user)));
	}

	private List<User> staff() {
		return List.of(business.getOwner(), employee, testUsers.create(UserRole.ADMIN));
	}

	private void cancelByEmployee(Booking booking) {
		jdbc.update("""
				UPDATE bookings SET status = 'CANCELLED', cancelled_at = now(), cancelled_by_user_id = ?,
					cancelled_by_name = ?, cancelled_by_role = 'EMPLOYEE', cancel_reason = 'Zemin bakımı'
				WHERE id = ?""", employee.getId(), employee.getFullName(), booking.getId());
	}

	/** Verilen anda maçın başlayıp başlamadığı ve bitip bitmediği denetlenir. */
	private void assertProgress(Instant now, boolean started, boolean ended) throws Exception {
		clock.set(now);
		detail(player, booking).andExpect(jsonPath("$.started").value(started))
				.andExpect(jsonPath("$.ended").value(ended));
	}

	/** Pazartesi gününün saati. */
	private Instant slot(int hour) {
		return TurkeyTime.at(monday, hour);
	}

}
