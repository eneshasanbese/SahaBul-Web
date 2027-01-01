package com.sahabul.e2e.agent.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.BookingRepository;
import com.sahabul.repository.UserRepository;
import com.sahabul.support.BrowserTestBase;
import com.sahabul.util.TurkeyTime;

/** Ekran 4: Ayırdığı saat varken davetin kabul edilememesi. */
class InvitationBlockerHoldPageTest extends BrowserTestBase {

	private static final String CODE = "123456";

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private BookingRepository bookingRepository;

	private Business business;

	@BeforeEach
	void saveBusiness() {
		business = testBusinesses.create();
	}

	@Test
	@DisplayName("Ayırdığı saat olan oyuncu daveti kabul edemez ve saat engel olarak listelenir (FR-67)")
	void showsHoldBlocker() {
		User player = savePlayer();
		Booking hold = testBusinesses.addHold(testBusinesses.addPublishedPitch(business),
				TurkeyTime.at(LocalDate.now(TurkeyTime.ZONE).plusDays(3), 20),
				TurkeyTime.at(LocalDate.now(TurkeyTime.ZONE).plusDays(3), 20).plus(Duration.ofMinutes(15)));
		hold.setPlayer(player);
		bookingRepository.save(hold);
		testInvitations.invite(business, player.getEmail(), CODE);
		loginAs(player);
		open("/account");
		click("open-invitation");
		find("player-invitation-form");
		type("field-code", CODE);
		click("submit");

		waitForText("blockers", "Daveti henüz kabul edemezsin.");
		waitForText("blocker-0", "Ayırdığın saat");
		waitForText("blocker-0", "Örnek Halı Saha · A Sahası · ");
		waitForText("blocker-0", "20:00");
		click("close-result");
		waitForAddress("/account");
		assertThat(roleOf(player.getEmail())).isEqualTo(UserRole.PLAYER);
	}

	private User savePlayer() {
		User player = testUsers.create(UserRole.PLAYER);
		givePassword(player);
		return player;
	}

	private UserRole roleOf(String email) {
		for (User user : userRepository.findAll()) {
			if (user.getEmail().equals(email)) {
				return user.getRole();
			}
		}
		throw new AssertionError("Hesap yok: " + email);
	}

}
