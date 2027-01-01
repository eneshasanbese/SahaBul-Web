package com.sahabul.integration.agent.staff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.User;
import com.sahabul.repository.BookingRepository;
import com.sahabul.repository.UserRepository;
import com.sahabul.support.FakeMailService;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestInvitations;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

@Tag("integration")
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, TestInvitations.class,
		FakeMailService.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class EmployeeRecordNameTest {

	private static final String EMAIL = "calisan@example.com";

	private static final String PHONE = "+905550000001";

	private static final String PASSWORD = "parola12";

	private static final String CODE = "012345";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private FakeMailService mail;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

	@Autowired
	private TestInvitations testInvitations;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private BookingRepository bookingRepository;

	@Autowired
	private JdbcTemplate jdbc;

	private Business business;

	private Pitch pitch;

	@BeforeEach
	void saveBusiness() {
		jdbc.execute("TRUNCATE users CASCADE");
		mail.reset();
		clock.reset();
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
	}

	@Test
	@DisplayName("Çalışan çıkarılsa veya adı değiştirilse bile çalışanken oluşturduğu telefon rezervasyonundaki createdByName alanı değişmez (FR-14)")
	void employeeRecordNameRemainsUnchanged() throws Exception {
		testInvitations.invite(business, EMAIL, CODE);
		accept(EMAIL, CODE, PHONE).andExpect(status().isOk());

		User employee = findUser(EMAIL);
		String originalName = employee.getFullName();

		Booking booking = new Booking();
		booking.setPitch(pitch);
		booking.setSource(com.sahabul.enums.BookingSource.PHONE);
		booking.setStatus(com.sahabul.enums.BookingStatus.CONFIRMED);
		booking.setStartsAt(Instant.now().truncatedTo(ChronoUnit.HOURS).plus(java.time.Duration.ofDays(1)).plus(java.time.Duration.ofHours(10)));
		booking.setPrice(new BigDecimal("1500"));
		booking.setCustomerName("Örnek Müşteri");
		booking.setCustomerPhone("+905000000000");
		booking.setCreatedByUser(employee);
		booking.setCreatedByName(employee.getFullName());
		bookingRepository.save(booking);

		Long employeeId = jdbc.queryForObject(
				"SELECT e.id FROM employees e JOIN users u ON u.id = e.user_id WHERE u.email = ? AND e.ended_at IS NULL",
				Long.class, EMAIL);
		remove(business, employeeId).andExpect(status().isOk());

		jdbc.update("UPDATE users SET full_name = 'Yeni Ad' WHERE id = ?", employee.getId());

		Booking savedBooking = bookingRepository.findById(booking.getId()).orElseThrow();
		assertThat(savedBooking.getCreatedByName()).isEqualTo(originalName);
	}

	private ResultActions accept(String email, String code, String phone) throws Exception {
		return mvc.perform(MockMvcRequestBuilders.post("/api/invitations/accept")
				.contentType(MediaType.APPLICATION_JSON).content("{\"email\": \"%s\", \"code\": \"%s\", \"phone\": \"%s\", \"password\": \"%s\"}"
						.formatted(email, code, phone, PASSWORD)));
	}

	private ResultActions remove(Business business, Long employeeId) throws Exception {
		return post(business.getOwner(), "/api/business/employees/" + employeeId + "/remove", "");
	}

	private ResultActions post(User user, String address, String body) throws Exception {
		return mvc.perform(MockMvcRequestBuilders.post(address).header("Authorization", testUsers.login(user))
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private User findUser(String email) {
		Long id = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
		return userRepository.findById(id).orElseThrow();
	}

}
