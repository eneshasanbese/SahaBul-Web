package com.sahabul.e2e.agent.review;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.Review;
import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.repository.ReviewReplyRepository;
import com.sahabul.support.BrowserTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class ReviewDuplicateReplyE2ETest extends BrowserTestBase {

	@Autowired
	private ReviewReplyRepository reviewReplyRepository;

	private Business business;

	private Pitch pitch;

	@BeforeEach
	void preparePitch() {
		business = testBusinesses.create();
		pitch = testBusinesses.addPublishedPitch(business);
	}

	@Test
	@DisplayName("Kişi aynı cevabı tekrar gönderirse ikinci cevap oluşmaz (FR-47)")
	void duplicateReplyNotCreated() {
		Review review = testBusinesses.addReview(pitch, 5);
		User player = testUsers.create(UserRole.PLAYER);
		loginAs(player);
		open("/pitches/" + pitch.getId() + "/reviews");

		click("write-reply-" + review.getId());
		type("field-text", "Harika saha.");
		click("submit");
		waitUntilGone("reply-dialog");

		assertThat(reviewReplyRepository.count()).isEqualTo(1);

		click("write-reply-" + review.getId());
		type("field-text", "Harika saha.");
		click(
				"submit");
		waitUntilGone("reply-dialog");

		assertThat(reviewReplyRepository.count()).isEqualTo(1);
	}

}
