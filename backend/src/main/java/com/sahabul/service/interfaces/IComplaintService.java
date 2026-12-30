package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.complaint.ComplaintRequest;

/**
 * İçeriği şikâyet etme (FR-62). Kişi içeriği göremiyorsa veya içerik kaldırılmışsa {@code NOT_FOUND}, şikâyet etmeye
 * yetkisi yoksa {@code ACCESS_DENIED} hatası alır. Aynı içeriğe ikinci şikâyette hiçbir şey değişmez.
 */
public interface IComplaintService {

	void complainAboutReview(CurrentUser currentUser, Long reviewId, ComplaintRequest request);

	void complainAboutReply(CurrentUser currentUser, Long replyId, ComplaintRequest request);

	void complainAboutAd(CurrentUser currentUser, Long adId, ComplaintRequest request);

}
