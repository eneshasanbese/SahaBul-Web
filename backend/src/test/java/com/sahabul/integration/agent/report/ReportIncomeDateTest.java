package com.sahabul.integration.agent.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkeyTime;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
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
class ReportIncomeDateTest {

	private static final LocalDate LONG_AGO = LocalDate.of(2026, 1, 1);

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
	private String ownerLogin;
	private LocalDate monday;
	private LocalDate lastMonday;

	@BeforeEach
	void setUp() {
		jdbc.execute("TRUNCATE users CASCADE");
		monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		lastMonday = monday.minusDays(7);
		clock.set(slot(monday, 12).plusSeconds(30 * 60));
		business = testBusinesses.create();
		pitch = testBusinesses.addPitch(business);
		ownerLogin = testUsers.login(business.getOwner());
	}

	@Test
	@DisplayName("Gelir ödeme tarihine değil maç tarihine yazılır ve yalnız başlamış maçlar sayılır (FR-60)")
	void incomeAssignedToMatchDate() throws Exception {
		openEveryDay(pitch, LONG_AGO, 10, 0);

		Booking booking1 = testBusinesses.addBooking(pitch, slot(lastMonday, 18));
		Booking booking2 = testBusinesses.addBooking(pitch, slot(lastMonday, 19));
		pay(booking1, "500");
		pay(booking2, "700");
		jdbc.update("UPDATE payments SET created_at = ? WHERE booking_id = ?", java.sql.Timestamp.from(LONG_AGO.atStartOfDay(TurkeyTime.ZONE).toInstant()), booking1.getId());

		Booking startedBooking = testBusinesses.addBooking(pitch, slot(monday, 12));
		Booking unstartedBooking = testBusinesses.addBooking(pitch, slot(monday, 13));
		pay(startedBooking, "400");
		pay(unstartedBooking, "1000");

		ResultActions lastWeekReport = report(lastMonday, lastMonday);
		assertIncome(lastWeekReport, 2, "1200", 0, "0", "1200");

		ResultActions todayReport = report(monday, monday);
		assertIncome(todayReport, 1, "400", 0, "0", "400");
	}

	private Instant slot(LocalDate date, int hour) {
		return TurkeyTime.at(date, hour);
	}

	private void openEveryDay(Pitch pitch, LocalDate validFrom, Integer openHour, Integer closeHour) {
		for (int day = 1; day <= 7; day++) {
			jdbc.update("INSERT INTO pitch_working_hours (pitch_id, day_of_week, open_hour, close_hour, valid_from) VALUES (?, ?, ?, ?, ?)", pitch.getId(), day, openHour, closeHour, validFrom);
		}
	}

	private void pay(Booking booking, String amount) {
		jdbc.update("INSERT INTO payments (booking_id, request_id, amount, status) VALUES (?, ?, ?, 'SUCCEEDED')", booking.getId(), UUID.randomUUID(), new BigDecimal(amount));
	}

	private ResultActions report(LocalDate from, LocalDate to) throws Exception {
		return mvc.perform(get("/api/business/report?from=" + from + "&to=" + to).header("Authorization", ownerLogin)).andExpect(status().isOk());
	}

	private void assertIncome(ResultActions report, int appBookings, String appIncome, int phoneBookings, String phoneIncome, String totalIncome) throws Exception {
		report.andExpect(content().json("{\"appBookings\": " + appBookings + ", \"appIncome\": " + appIncome + ", \"phoneBookings\": " + phoneBookings + ", \"phoneIncome\": " + phoneIncome + ", \"totalIncome\": " + totalIncome + "}"));
	}

}
