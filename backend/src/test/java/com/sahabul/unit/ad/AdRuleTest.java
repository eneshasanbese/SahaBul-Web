package com.sahabul.unit.ad;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Booking;
import com.sahabul.entity.JoinRequest;
import com.sahabul.entity.PlayerAd;
import com.sahabul.enums.AdStatus;
import com.sahabul.enums.JoinRequestStatus;
import com.sahabul.service.schedule.AdRule;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class AdRuleTest {

	private static final Instant MATCH = Instant.parse("2026-12-28T17:00:00Z");

	private static final Instant HALF_HOUR_BEFORE = Instant.parse("2026-12-28T16:30:00Z");

	@Test
	@DisplayName("Maça tam 30 dakika kala ilan açıktır (FR-55)")
	void isOpenAtHalfHour() {
		assertThat(AdRule.inTime(MATCH, HALF_HOUR_BEFORE)).isTrue();
		assertThat(AdRule.status(ad(AdStatus.OPEN), HALF_HOUR_BEFORE)).isEqualTo(AdStatus.OPEN);
		assertThat(AdRule.status(ad(AdStatus.FULL), HALF_HOUR_BEFORE)).isEqualTo(AdStatus.FULL);
	}

	@Test
	@DisplayName("Maça 30 dakikadan bir saniye az kalınca ilan kapanır (FR-55)")
	void closesAfterHalfHour() {
		Instant now = HALF_HOUR_BEFORE.plusSeconds(1);

		assertThat(AdRule.inTime(MATCH, now)).isFalse();
		assertThat(AdRule.status(ad(AdStatus.OPEN), now)).isEqualTo(AdStatus.CLOSED);
		assertThat(AdRule.status(ad(AdStatus.FULL), now)).isEqualTo(AdStatus.CLOSED);
	}

	@Test
	@DisplayName("Sahibinin kapattığı ilan, süresi olsa da kapalıdır (FR-55)")
	void keepsClosedAd() {
		assertThat(AdRule.status(ad(AdStatus.CLOSED), HALF_HOUR_BEFORE)).isEqualTo(AdStatus.CLOSED);
	}

	@Test
	@DisplayName("Şimdi ilanı açık kalan en erken maç 30 dakika sonradır (FR-55)")
	void findsEarliestMatch() {
		assertThat(AdRule.earliestMatch(HALF_HOUR_BEFORE)).isEqualTo(MATCH);
	}

	@Test
	@DisplayName("Maça tam 1 saat varken son saat başlamamıştır, bir saniye sonra başlar (FR-54)")
	void startsLastHour() {
		Instant hourBefore = Instant.parse("2026-12-28T16:00:00Z");

		assertThat(AdRule.lastHour(MATCH, hourBefore)).isFalse();
		assertThat(AdRule.lastHour(MATCH, hourBefore.plusSeconds(1))).isTrue();
	}

	@Test
	@DisplayName("Maç başladıktan sonra da katılım değiştirilemez (FR-54)")
	void keepsLastHourAfterMatchStarts() {
		assertThat(AdRule.lastHour(MATCH, MATCH.plusSeconds(1))).isTrue();
	}

	@Test
	@DisplayName("Cevap bekleyen istek maça tam 30 dakika kala bekler, bir saniye sonra düşer (FR-55)")
	void dropsPendingRequest() {
		JoinRequest request = request(JoinRequestStatus.PENDING);

		assertThat(AdRule.status(request, HALF_HOUR_BEFORE)).isEqualTo(JoinRequestStatus.PENDING);
		assertThat(AdRule.status(request, HALF_HOUR_BEFORE.plusSeconds(1))).isEqualTo(JoinRequestStatus.DROPPED);
	}

	@ParameterizedTest
	@EnumSource(value = JoinRequestStatus.class, mode = EnumSource.Mode.EXCLUDE, names = "PENDING")
	@DisplayName("Cevaplanmış isteğin durumu süre geçince değişmez (FR-55)")
	void keepsAnsweredRequest(JoinRequestStatus status) {
		assertThat(AdRule.status(request(status), MATCH)).isEqualTo(status);
	}

	private JoinRequest request(JoinRequestStatus status) {
		JoinRequest request = new JoinRequest();
		request.setAd(ad(AdStatus.OPEN));
		request.setStatus(status);
		return request;
	}

	private PlayerAd ad(AdStatus status) {
		Booking booking = new Booking();
		booking.setStartsAt(MATCH);
		PlayerAd ad = new PlayerAd();
		ad.setBooking(booking);
		ad.setStatus(status);
		return ad;
	}

}
