package com.sahabul.unit.service.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.enums.NotificationType;
import com.sahabul.service.event.ApplicationDecidedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ApplicationDecidedEventTest {

	private static final Long BUSINESS_ID = 18L;

	private static final Long OWNER_ID = 7L;

	@Test
	@DisplayName("Onay bildiriminde işletmenin adı yazar (FR-58)")
	void writesApproval() {
		ApplicationDecidedEvent event = new ApplicationDecidedEvent(BUSINESS_ID, OWNER_ID, "Merkez Halı Saha", true);

		assertThat(event.title()).isEqualTo("İşletmen onaylandı");
		assertThat(event.body()).isEqualTo("Merkez Halı Saha");
	}

	@Test
	@DisplayName("Ret bildirimi gerekçeye yönlendirir (FR-58)")
	void writesRejection() {
		ApplicationDecidedEvent event = new ApplicationDecidedEvent(BUSINESS_ID, OWNER_ID, "Merkez Halı Saha", false);

		assertThat(event.title()).isEqualTo("Başvurun reddedildi");
		assertThat(event.body()).isEqualTo("Gerekçeyi görmek için dokun.");
	}

	@Test
	@DisplayName("Bildirim işletmenin sahibine gider ve işletmeyi açar (FR-58)")
	void targetsOwnerAndBusiness() {
		ApplicationDecidedEvent event = new ApplicationDecidedEvent(BUSINESS_ID, OWNER_ID, "Merkez Halı Saha", true);

		assertThat(event.type()).isEqualTo(NotificationType.APPLICATION_DECIDED);
		assertThat(event.recipientIds()).containsExactly(OWNER_ID);
		assertThat(event.targetId()).isEqualTo(BUSINESS_ID);
	}

}
