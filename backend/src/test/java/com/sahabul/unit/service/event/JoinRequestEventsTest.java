package com.sahabul.unit.service.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.enums.NotificationType;
import com.sahabul.service.event.AdCancelledEvent;
import com.sahabul.service.event.JoinRequestAcceptedEvent;
import com.sahabul.service.event.JoinRequestReceivedEvent;
import com.sahabul.service.event.JoinRequestRejectedEvent;
import com.sahabul.service.event.NotificationEvent;
import com.sahabul.service.event.ParticipantLeftEvent;
import com.sahabul.service.event.ParticipantRemovedEvent;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class JoinRequestEventsTest {

	private static final Long AD_ID = 9L;

	private static final Long USER_ID = 7L;

	private static final String BUSINESS = "Merkez Halı Saha";

	private static final String PITCH = "A Sahası";

	/** Türkiye'de 26 Aralık Cumartesi 21:00. */
	private static final Instant MATCH = Instant.parse("2026-12-26T18:00:00Z");

	@Test
	@DisplayName("Yeni istek bildirimi (FR-58)")
	void tellsNewRequest() {
		NotificationEvent event = new JoinRequestReceivedEvent(AD_ID, USER_ID, BUSINESS, PITCH, MATCH);

		assertEvent(event, NotificationType.JOIN_REQUEST_RECEIVED, "İlanına istek geldi");
	}

	@Test
	@DisplayName("Vazgeçme bildirimi (FR-58)")
	void tellsLeaving() {
		NotificationEvent event = new ParticipantLeftEvent(AD_ID, USER_ID, BUSINESS, PITCH, MATCH);

		assertEvent(event, NotificationType.PARTICIPANT_LEFT, "Bir oyuncu maçtan vazgeçti");
	}

	@Test
	@DisplayName("Kabul bildirimi (FR-58)")
	void tellsAcceptance() {
		NotificationEvent event = new JoinRequestAcceptedEvent(AD_ID, USER_ID, BUSINESS, PITCH, MATCH);

		assertEvent(event, NotificationType.JOIN_REQUEST_ACCEPTED, "İsteğin kabul edildi");
	}

	@Test
	@DisplayName("Ret bildirimi (FR-58)")
	void tellsRejection() {
		NotificationEvent event = new JoinRequestRejectedEvent(AD_ID, USER_ID, BUSINESS, PITCH, MATCH);

		assertEvent(event, NotificationType.JOIN_REQUEST_REJECTED, "İsteğin reddedildi");
	}

	@Test
	@DisplayName("Çıkarılma bildirimi (FR-58)")
	void tellsRemoval() {
		NotificationEvent event = new ParticipantRemovedEvent(AD_ID, USER_ID, BUSINESS, PITCH, MATCH);

		assertEvent(event, NotificationType.PARTICIPANT_REMOVED, "Maçtan çıkarıldın");
	}

	@Test
	@DisplayName("İlanın iptali bildiriminde başlık, maçın iptal edilip edilmediğine göre değişir (FR-58)")
	void tellsCancelledAd() {
		NotificationEvent closed = new AdCancelledEvent(AD_ID, List.of(USER_ID), false, BUSINESS, PITCH, MATCH);
		NotificationEvent matchCancelled = new AdCancelledEvent(AD_ID, List.of(USER_ID), true, BUSINESS, PITCH, MATCH);

		assertEvent(closed, NotificationType.AD_CANCELLED, "İlan kapandı");
		assertEvent(matchCancelled, NotificationType.AD_CANCELLED, "Maç iptal edildi");
	}

	/** Hepsi verilen kişiye gider, ilanı açar ve açıklamasında maç yazar. */
	private void assertEvent(NotificationEvent event, NotificationType type, String title) {
		assertThat(event.type()).isEqualTo(type);
		assertThat(event.title()).isEqualTo(title);
		assertThat(event.recipientIds()).containsExactly(USER_ID);
		assertThat(event.targetId()).isEqualTo(AD_ID);
		assertThat(event.body()).isEqualTo("Merkez Halı Saha · A Sahası, Cmt 26 Ara, 21:00");
	}

}
