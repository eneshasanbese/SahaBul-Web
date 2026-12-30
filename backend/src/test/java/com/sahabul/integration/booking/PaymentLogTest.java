package com.sahabul.integration.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.sahabul.entity.Booking;
import com.sahabul.entity.Pitch;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkeyTime;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

/** Kart bilgisi hiçbir durumda loga ve cevaba yazılmaz. Test, ödeme boyunca ekrana yazılan her şeyi okur. */
@Tag("integration")
@ExtendWith(OutputCaptureExtension.class)
@Import({TestcontainersConfiguration.class, TestUsers.class, TestBusinesses.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class PaymentLogTest {

	private static final String CARD_HOLDER = "Gizli Kartsahibi";

	private static final String EXPIRY = "11/47";

	private static final String CVV = "907";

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

	private Booking booking;

	private String playerLogin;

	@BeforeEach
	void saveHold() {
		jdbc.execute("TRUNCATE users CASCADE");
		clock.reset();
		Pitch pitch = testBusinesses.addPublishedPitch(testBusinesses.create());
		Instant startsAt = TurkeyTime.at(LocalDate.now(TurkeyTime.ZONE).plusDays(2), 20);
		booking = testBusinesses.addHold(pitch, startsAt, Instant.now().plusSeconds(200));
		playerLogin = testUsers.login(booking.getPlayer());
	}

	@Test
	@DisplayName("Başarılı ödemede kart bilgisi yazılmaz (FR-39)")
	void hidesCardOfSuccessfulPayment(CapturedOutput output) throws Exception {
		assertCardIsHidden(output, "4111111111111111", paymentBody("4111111111111111"), 200);
	}

	@Test
	@DisplayName("Reddedilen ödemede kart bilgisi yazılmaz (FR-39)")
	void hidesDeclinedCard(CapturedOutput output) throws Exception {
		assertCardIsHidden(output, "4000000000000002", paymentBody("4000000000000002"), 200);
	}

	@Test
	@DisplayName("Doğrulamadan geçmeyen kart numarası yazılmaz (FR-39)")
	void hidesInvalidCard(CapturedOutput output) throws Exception {
		assertCardIsHidden(output, "4111111111111112", paymentBody("4111111111111112"), 400);
	}

	@Test
	@DisplayName("Bozuk JSON'daki kart bilgisi yazılmaz (FR-39)")
	void hidesCardInBrokenJson(CapturedOutput output) throws Exception {
		String brokenBody = paymentBody("4111111111111111").replace("}", "");

		assertCardIsHidden(output, "4111111111111111", brokenBody, 400);
	}

	@Test
	@DisplayName("Beklenmeyen hatada kart bilgisi yazılmaz (FR-39)")
	void hidesCardWhenPaymentFails(CapturedOutput output) throws Exception {
		// Veritabanı hiçbir ödemeyi kabul etmez
		jdbc.execute("ALTER TABLE payments ADD CONSTRAINT ck_payments_test CHECK (false)");
		try {
			assertCardIsHidden(output, "4111111111111111", paymentBody("4111111111111111"), 500);
			assertThat(output).contains("Beklenmeyen hata");
		} finally {
			jdbc.execute("ALTER TABLE payments DROP CONSTRAINT ck_payments_test");
		}
	}

	// Yardımcılar

	private String paymentBody(String cardNumber) {
		return """
				{"requestId": "%s", "cardHolder": "%s", "cardNumber": "%s", "expiry": "%s", "cvv": "%s"}"""
				.formatted(UUID.randomUUID(), CARD_HOLDER, cardNumber, EXPIRY, CVV);
	}

	private void assertCardIsHidden(CapturedOutput output, String cardNumber, String body, int expectedStatus)
			throws Exception {
		int logStart = output.getAll().length();

		MockHttpServletResponse response = mvc.perform(post("/api/bookings/" + booking.getId() + "/payments")
				.header("Authorization", playerLogin)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body)).andReturn().getResponse();

		assertThat(response.getStatus()).isEqualTo(expectedStatus);
		String log = output.getAll().substring(logStart);
		for (String text : new String[] {log, response.getContentAsString()}) {
			assertThat(text).doesNotContain(cardNumber, CARD_HOLDER, EXPIRY);
			// Logdaki saatte ve satır numarasında da 907 geçebilir; onlardan önce nokta veya iki nokta vardır
			assertThat(text).doesNotContainPattern("[^\\d.:]" + CVV + "\\b");
		}
	}

}
