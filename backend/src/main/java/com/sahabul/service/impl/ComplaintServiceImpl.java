package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.complaint.ComplaintRequest;
import com.sahabul.entity.Complaint;
import com.sahabul.entity.PlayerAd;
import com.sahabul.entity.Review;
import com.sahabul.entity.ReviewReply;
import com.sahabul.entity.User;
import com.sahabul.enums.AdCloseReason;
import com.sahabul.enums.AdStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.ForbiddenException;
import com.sahabul.exception.NotFoundException;
import com.sahabul.repository.ComplaintRepository;
import com.sahabul.repository.JoinRequestRepository;
import com.sahabul.repository.PlayerAdRepository;
import com.sahabul.repository.ReviewReplyRepository;
import com.sahabul.repository.ReviewRepository;
import com.sahabul.repository.UserRepository;
import com.sahabul.service.interfaces.IBusinessAccessService;
import com.sahabul.service.interfaces.IComplaintService;
import com.sahabul.service.interfaces.IPitchVisibilityService;
import com.sahabul.service.schedule.AdRule;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Önce içerik kilitlenir (cevapta yorumu), her şey ondan sonra okunur. İçeriği kaldıran işlem de aynı kilidi alır;
 * kaldırılmış içeriğin bekleyen şikâyeti kalmaz.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class ComplaintServiceImpl implements IComplaintService {

	private final IPitchVisibilityService pitchVisibilityService;

	private final IBusinessAccessService businessAccessService;

	private final ComplaintRepository complaintRepository;

	private final ReviewRepository reviewRepository;

	private final ReviewReplyRepository reviewReplyRepository;

	private final PlayerAdRepository playerAdRepository;

	private final JoinRequestRepository joinRequestRepository;

	private final UserRepository userRepository;

	private final Clock clock;

	@Override
	public void complainAboutReview(CurrentUser currentUser, Long reviewId, ComplaintRequest request) {
		Review review = reviewRepository.lockVisible(reviewId).orElseThrow(this::notFound);
		requireReachable(currentUser, review);
		requireAllowed(ComplaintRule.allows(currentUser, review));
		if (!complaintRepository.existsByReporterIdAndReviewId(currentUser.userId(), reviewId)) {
			Complaint complaint = newComplaint(currentUser, request);
			complaint.setReview(review);
			complaintRepository.save(complaint);
		}
	}

	@Override
	public void complainAboutReply(CurrentUser currentUser, Long replyId, ComplaintRequest request) {
		Long reviewId = reviewReplyRepository.findReviewId(replyId).orElseThrow(this::notFound);
		Review review = reviewRepository.lockVisible(reviewId).orElseThrow(this::notFound);
		ReviewReply reply = reviewReplyRepository.findById(replyId)
				.filter(found -> found.getRemovedAt() == null)
				.orElseThrow(this::notFound);
		requireReachable(currentUser, review);
		requireAllowed(ComplaintRule.allows(currentUser, reply));
		if (!complaintRepository.existsByReporterIdAndReplyId(currentUser.userId(), replyId)) {
			Complaint complaint = newComplaint(currentUser, request);
			complaint.setReply(reply);
			complaintRepository.save(complaint);
		}
	}

	@Override
	public void complainAboutAd(CurrentUser currentUser, Long adId, ComplaintRequest request) {
		PlayerAd ad = playerAdRepository.lockById(adId)
				.filter(found -> found.getCloseReason() != AdCloseReason.REMOVED)
				.orElseThrow(this::notFound);
		requireAllowed(ComplaintRule.allows(currentUser, ad));
		// Kapanmış ilanı yalnız ona isteği olan oyuncu görür
		if (AdRule.status(ad, clock.instant()) == AdStatus.CLOSED
				&& !joinRequestRepository.existsByAdIdAndPlayerId(adId, currentUser.userId())) {
			throw notFound();
		}
		if (!complaintRepository.existsByReporterIdAndAdId(currentUser.userId(), adId)) {
			Complaint complaint = newComplaint(currentUser, request);
			complaint.setAd(ad);
			complaintRepository.save(complaint);
		}
	}

	/** Oyuncu yalnız görünen sahanın, sahip ve çalışan yalnız kendi sahasının yorumlarına ulaşır. */
	private void requireReachable(CurrentUser currentUser, Review review) {
		Long pitchId = review.getBooking().getPitch().getId();
		if (currentUser.role() == UserRole.PLAYER) {
			pitchVisibilityService.requireVisible(pitchId);
		} else {
			businessAccessService.requirePitch(currentUser, pitchId);
		}
	}

	private void requireAllowed(boolean allowed) {
		if (!allowed) {
			throw new ForbiddenException(ErrorCode.ACCESS_DENIED);
		}
	}

	private Complaint newComplaint(CurrentUser currentUser, ComplaintRequest request) {
		User reporter = userRepository.findById(currentUser.userId()).orElseThrow();
		Complaint complaint = new Complaint();
		complaint.setReporter(reporter);
		complaint.setReporterName(reporter.getFullName());
		complaint.setReason(request.reason());
		complaint.setDescription(request.description());
		return complaint;
	}

	private NotFoundException notFound() {
		return new NotFoundException(ErrorCode.NOT_FOUND);
	}

}
