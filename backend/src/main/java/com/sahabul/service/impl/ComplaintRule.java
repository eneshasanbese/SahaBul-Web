package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.entity.PlayerAd;
import com.sahabul.entity.Review;
import com.sahabul.entity.ReviewReply;
import com.sahabul.enums.AdCloseReason;
import com.sahabul.enums.UserRole;

/**
 * Kişinin, görebildiği bir içeriği şikâyet edip edemeyeceği (FR-62). Kimse kendi yazdığını; sahip ve çalışan, işletme
 * adına yazılmış cevabı şikâyet edemez. İçeriği görüp göremediğine çağıran bakar.
 */
final class ComplaintRule {

	private ComplaintRule() {
	}

	static boolean allows(CurrentUser currentUser, Review review) {
		return !review.getBooking().getPlayer().getId().equals(currentUser.userId());
	}

	static boolean allows(CurrentUser currentUser, ReviewReply reply) {
		boolean own = reply.getAuthor().getId().equals(currentUser.userId());
		return !own && (currentUser.role() == UserRole.PLAYER || !reply.isBusinessReply());
	}

	/** Kaldırılmış ilan, ona isteği olan oyuncuya görünmeyi sürdürür ama şikâyet edilemez. */
	static boolean allows(CurrentUser currentUser, PlayerAd ad) {
		return !ad.getBooking().getPlayer().getId().equals(currentUser.userId())
				&& ad.getCloseReason() != AdCloseReason.REMOVED;
	}

}
