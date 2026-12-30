package com.sahabul.unit.service.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.enums.NotificationType;
import com.sahabul.service.event.NewReviewEvent;
import com.sahabul.service.event.ReviewRepliedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ReviewEventsTest {

	private static final Long REVIEW_ID = 12L;

	@Test
	@DisplayName("Yeni yorum bildirimi sahibe yalnız saha adıyla gider, yorumu açar (FR-58)")
	void tellsOwner() {
		NewReviewEvent event = new NewReviewEvent(REVIEW_ID, 8L, "A Sahası");

		assertThat(event.type()).isEqualTo(NotificationType.NEW_REVIEW);
		assertThat(event.recipientIds()).containsExactly(8L);
		assertThat(event.targetId()).isEqualTo(REVIEW_ID);
		assertThat(event.title()).isEqualTo("Yeni yorum yapıldı");
		assertThat(event.body()).isEqualTo("A Sahası");
	}

	@Test
	@DisplayName("Cevap bildirimi yorumu yazana işletme ve saha adıyla gider, yorumu açar (FR-58)")
	void tellsReviewer() {
		ReviewRepliedEvent event = new ReviewRepliedEvent(REVIEW_ID, 7L, "Merkez Halı Saha", "A Sahası");

		assertThat(event.type()).isEqualTo(NotificationType.REVIEW_REPLIED);
		assertThat(event.recipientIds()).containsExactly(7L);
		assertThat(event.targetId()).isEqualTo(REVIEW_ID);
		assertThat(event.title()).isEqualTo("Yorumuna cevap geldi");
		assertThat(event.body()).isEqualTo("Merkez Halı Saha · A Sahası");
	}

}
