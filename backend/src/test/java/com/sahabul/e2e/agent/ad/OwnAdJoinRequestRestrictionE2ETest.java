package com.sahabul.e2e.agent.ad;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.AdPosition;
import com.sahabul.entity.PlayerAd;
import com.sahabul.enums.PlayerLevel;
import com.sahabul.enums.PlayerPosition;
import com.sahabul.repository.JoinRequestRepository;
import com.sahabul.support.BrowserTestBase;
import com.sahabul.util.TurkeyTime;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class OwnAdJoinRequestRestrictionE2ETest extends BrowserTestBase {

	private final Instant match = TurkeyTime.at(LocalDate.now(TurkeyTime.ZONE).plusDays(2), 20);

	@Autowired
	private JoinRequestRepository joinRequestRepository;

	private PlayerAd ad;

	private AdPosition forward;

	@BeforeEach
	void prepareAd() {
		ad = testAds.add(testBusinesses.addBooking(testBusinesses.addPublishedPitch(testBusinesses.create()), match));
		forward = testAds.addPosition(ad, PlayerPosition.FORWARD, PlayerLevel.ADVANCED, 1);
	}

	@Test
	@DisplayName("İlanı açan oyuncu kendi ilanındaki satıra katılma isteği gönderemez (FR-51)")
	void cannotSendRequestToOwnAd() {
		loginAs(ad.getBooking().getPlayer());
		open("/ads/" + ad.getId());

		assertThat(find("position-" + forward.getId()).getTagName()).isNotEqualTo("button");
		assertThat(joinRequestRepository.count()).isEqualTo(0);
	}

}
