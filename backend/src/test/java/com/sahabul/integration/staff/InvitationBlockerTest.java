package com.sahabul.integration.staff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sahabul.entity.AdPosition;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.User;
import com.sahabul.enums.JoinRequestStatus;
import com.sahabul.enums.PlayerLevel;
import com.sahabul.enums.PlayerPosition;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.BookingRepository;
import com.sahabul.support.MutableClock;
import com.sahabul.support.TestAds;
import com.sahabul.support.TestBusinesses;
import com.sahabul.support.TestInvitations;
import com.sahabul.support.TestUsers;
import com.sahabul.support.TestcontainersConfiguration;
import com.sahabul.util.TurkeyTime;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
		TestAds.class, MutableClock.class})
@SpringBootTest
@AutoConfigureMockMvc
class InvitationBlockerTest {

	private static final String CODE = "012345";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private MutableClock clock;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private TestBusinesses testBusinesses;

	@Autowired
	private TestInvitations testInvitations;

	@Autowired
	private TestAds testAds;

	@Autowired
	private BookingRepository bookingRepository;

	@Autowired
	private JdbcTemplate jdbc;

	private Business business;

	private Pitch pitch;

	/** Davet edilen oyuncu. */
	private User player;

	private LocalDate monday;

	/** Her test pazartesi 12:35'te başlar: 12:00 maçı sürüyor, 13:00 maçına 30 dakikadan az var. */
	@BeforeEach
	void invitePlayer() {
		jdbc.execute("TRUNCATE users CASCADE");
		monday = LocalDate.now(TurkeyTime.ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
		clock.set(TurkeyTime.at(monday, 12).plus(Duration.ofMinutes(35)));
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
		player = testUsers.create(UserRole.PLAYER);
		testInvitations.invite(business, player.getEmail(), CODE);
	}

	@Test
	@DisplayName("Beş engel türü maç sırasıyla listelenir ve oyuncunun rolü değişmez (FR-67)")
	void listsBlockers() throws Exception {
		addRequest(slot(17), JoinRequestStatus.ACCEPTED);
		addRequest(slot(16), JoinRequestStatus.PENDING);
		testAds.addWithForward(addBooking(slot(15)));
		addHold(slot(14), Duration.ofMinutes(5));

		accept().andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INVITATION_BLOCKED"))
				.andExpect(jsonPath("$.detail").value("Daveti henüz kabul edemezsin."))
				.andExpect(jsonPath("$.blockers[*].type",
						contains("HOLD", "BOOKING", "AD", "JOIN_REQUEST", "PARTICIPATION")))
				.andExpect(jsonPath("$.blockers[0].businessName").value("Örnek Halı Saha"))
				.andExpect(jsonPath("$.blockers[0].pitchName").value("A Sahası"))
				.andExpect(jsonPath("$.blockers[*].startsAt", contains(slot(14).toString(), slot(15).toString(),
						slot(15).toString(), slot(16).toString(), slot(17).toString())));

		assertThat(roleOfPlayer()).isEqualTo("PLAYER");
		assertThat(jdbc.queryForObject("SELECT count(accepted_at) FROM invitation_recipients", Integer.class)).isZero();
	}

	@Test
	@DisplayName("Süren maç, süresi dolmuş ayırma ve sonuçlanmış istek engel değildir (FR-67)")
	void ignoresFinishedRecords() throws Exception {
		addBooking(slot(12));
		addHold(slot(14), Duration.ofMinutes(-1));
		addRequest(slot(15), JoinRequestStatus.REJECTED);
		addRequest(slot(16), JoinRequestStatus.LEFT);
		// Sürmekte olan maça kabul edilmiş istek
		addRequest(testBusinesses.addPublishedPitch(business, "B Sahası"), slot(12), JoinRequestStatus.ACCEPTED);

		accept().andExpect(status().isNoContent());

		assertThat(roleOfPlayer()).isEqualTo("EMPLOYEE");
	}

	@Test
	@DisplayName("Maça 30 dakikadan az kalınca düşen istek engel değildir, rezervasyonun kendisi engeldir (FR-55, FR-67)")
	void ignoresExpiredAdAndRequest() throws Exception {
		addRequest(slot(13), JoinRequestStatus.PENDING);
		testAds.addWithForward(addBooking(testBusinesses.addPublishedPitch(business, "B Sahası"), slot(13)));

		accept().andExpect(status().isConflict())
				.andExpect(jsonPath("$.blockers[*].type", contains("BOOKING")));
	}

	@Test
	@DisplayName("İptal edilen maç ve başkalarının kayıtları engel değildir (FR-67)")
	void ignoresCancelledAndOthers() throws Exception {
		addRequest(slot(15), JoinRequestStatus.ACCEPTED);
		addBooking(slot(16));
		jdbc.update("""
				UPDATE bookings SET status = 'CANCELLED', cancelled_at = now(), cancelled_by_user_id = ?,
					cancelled_by_name = 'Örnek Kişi', cancelled_by_role = 'PLAYER'""", player.getId());
		testAds.addWithForward(testBusinesses.addBooking(pitch, slot(17)));

		accept().andExpect(status().isNoContent());
	}

	@Test
	@DisplayName("Engeller bitince aynı kodla kabul edilir (FR-67)")
	void acceptsAfterBlockersEnd() throws Exception {
		addBooking(slot(14));
		accept().andExpect(status().isConflict()).andExpect(jsonPath("$.blockers", hasSize(1)));

		clock.set(slot(14).plusSeconds(1));

		accept().andExpect(status().isNoContent());
	}

	@Test
	@DisplayName("Aynı anda gelen kabul, saat ayırma ve istekten sonra çalışanın etkin ayırması veya isteği kalmaz (FR-67)")
	void leavesNoRecordBehind() throws Exception {
		AdPosition row = testAds.addPosition(testAds.add(testBusinesses.addBooking(pitch, slot(20))),
				PlayerPosition.ANY, PlayerLevel.BEGINNER, 10);

		try (ExecutorService executor = Executors.newFixedThreadPool(3)) {
			// Hangisinin önce işleneceği belli değildir; 8 ayrı oyuncuda denenir
			for (int hour = 10; hour < 18; hour++) {
				Instant startsAt = TurkeyTime.at(monday.plusDays(1), hour);
				User tried = testUsers.create(UserRole.PLAYER);
				testInvitations.invite(business, tried.getEmail(), CODE);

				Future<Integer> accept = executor.submit(() -> statusOf(accept(tried)));
				Future<Integer> hold = executor.submit(() -> statusOf(post(tried, "/api/bookings",
						"{\"pitchId\": %d, \"startsAt\": \"%s\"}".formatted(pitch.getId(), startsAt))));
				Future<Integer> request = executor.submit(() -> statusOf(post(tried,
						"/api/ads/" + row.getAd().getId() + "/requests",
						"{\"positionId\": %d}".formatted(row.getId()))));

				int acceptStatus = accept.get(30, TimeUnit.SECONDS);
				assertThat(acceptStatus).isIn(204, 409);
				// Çalışan olan kişi 401 veya (oturumu kapanmadan rolü okunduysa) 403 alır
				assertThat(hold.get(30, TimeUnit.SECONDS)).isIn(201, 401, 403);
				assertThat(request.get(30, TimeUnit.SECONDS)).isIn(201, 401, 403);
				int activeRecords = countActiveRecords(tried);
				if (acceptStatus == 204) {
					assertThat(activeRecords).isZero();
				} else {
					assertThat(activeRecords).isPositive();
				}
			}
		}
	}

	// Yardımcılar

	private Instant slot(int hour) {
		return TurkeyTime.at(monday, hour);
	}

	private Booking addBooking(Instant startsAt) {
		return addBooking(pitch, startsAt);
	}

	/** Davet edilen oyuncunun rezervasyonu. */
	private Booking addBooking(Pitch pitch, Instant startsAt) {
		Booking booking = testBusinesses.addBooking(pitch, startsAt);
		booking.setPlayer(player);
		return bookingRepository.save(booking);
	}

	/** Davet edilen oyuncunun, süresi {@code remaining} kadar sonra dolacak ayırması. */
	private void addHold(Instant startsAt, Duration remaining) {
		Booking hold = testBusinesses.addHold(pitch, startsAt, clock.instant().plus(remaining));
		hold.setPlayer(player);
		bookingRepository.save(hold);
	}

	private void addRequest(Instant startsAt, JoinRequestStatus status) {
		addRequest(pitch, startsAt, status);
	}

	/** Davet edilen oyuncunun, başkasının ilanına gönderdiği istek. */
	private void addRequest(Pitch pitch, Instant startsAt, JoinRequestStatus status) {
		AdPosition row = testAds.addPosition(testAds.add(testBusinesses.addBooking(pitch, startsAt)),
				PlayerPosition.FORWARD, PlayerLevel.ADVANCED, 1);
		testAds.addRequest(row, player, status);
	}

	private ResultActions accept() throws Exception {
		return accept(player);
	}

	private ResultActions accept(User user) throws Exception {
		return post(user, "/api/invitations/accept-as-player", "{\"code\": \"" + CODE + "\"}");
	}

	private ResultActions post(User user, String address, String body) throws Exception {
		return mvc.perform(MockMvcRequestBuilders.post(address).header("Authorization", testUsers.login(user))
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private int statusOf(ResultActions response) {
		return response.andReturn().getResponse().getStatus();
	}

	private String roleOfPlayer() {
		return jdbc.queryForObject("SELECT role FROM users WHERE id = ?", String.class, player.getId());
	}

	private int countActiveRecords(User user) {
		return jdbc.queryForObject("""
				SELECT (SELECT count(*) FROM bookings WHERE player_id = ? AND status IN ('HELD', 'CONFIRMED'))
					+ (SELECT count(*) FROM join_requests WHERE player_id = ? AND status IN ('PENDING', 'ACCEPTED'))""",
				Integer.class, user.getId(), user.getId());
	}

}
