package com.sahabul.service.impl;

import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.business.PendingCountResponse;
import com.sahabul.dto.complaint.ComplaintAdResponse;
import com.sahabul.dto.complaint.ComplaintCardResponse;
import com.sahabul.dto.complaint.ComplaintDetailResponse;
import com.sahabul.dto.complaint.ComplaintStatus;
import com.sahabul.dto.complaint.ComplaintType;
import com.sahabul.dto.complaint.ContentRemovalResponse;
import com.sahabul.dto.discovery.ReviewReplyResponse;
import com.sahabul.dto.discovery.ReviewResponse;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Complaint;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.PlayerAd;
import com.sahabul.entity.Review;
import com.sahabul.entity.ReviewReply;
import com.sahabul.enums.AdCloseReason;
import com.sahabul.enums.ComplaintResult;
import com.sahabul.exception.ConflictException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.NotFoundException;
import com.sahabul.repository.ComplaintRepository;
import com.sahabul.repository.ComplaintRepository.LockTarget;
import com.sahabul.repository.PlayerAdRepository;
import com.sahabul.repository.ReviewRepository;
import com.sahabul.service.interfaces.IAdClosingService;
import com.sahabul.service.interfaces.IAdService;
import com.sahabul.service.interfaces.IComplaintAdminService;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ComplaintAdminServiceImpl implements IComplaintAdminService {

	private final IAdService adService;

	private final IAdClosingService adClosingService;

	private final ComplaintRepository complaintRepository;

	private final ReviewRepository reviewRepository;

	private final PlayerAdRepository playerAdRepository;

	private final Clock clock;

	// Okuma

	@Override
	public PageResponse<ComplaintCardResponse> list(ComplaintStatus status, ComplaintType type, PageQuery query) {
		String typeName = type == null ? null : type.name();
		Page<Complaint> complaints = status == ComplaintStatus.PENDING
				? complaintRepository.findPending(typeName, query.toPageable())
				: complaintRepository.findResolved(typeName, query.toPageable());
		return PageResponse.of(complaints.map(this::toCard));
	}

	@Override
	public PendingCountResponse countPending() {
		return new PendingCountResponse(complaintRepository.countByResultIsNull());
	}

	@Override
	public ComplaintDetailResponse detail(Long complaintId) {
		Complaint complaint = complaintRepository.findDetail(complaintId).orElseThrow(this::notFound);
		Pitch pitch = bookingOf(complaint).getPitch();
		long otherPendingCount = 0;
		long replyPendingCount = 0;
		if (complaint.getResult() == null) {
			// Şikâyetin kendisi sayılmaz
			otherPendingCount = findPendingOfContent(complaint).size() - 1;
			if (complaint.getReview() != null) {
				replyPendingCount = complaintRepository.findPendingOfRepliesOf(complaint.getReview().getId()).size();
			}
		}
		return new ComplaintDetailResponse(complaintId, typeOf(complaint), complaint.getReason(),
				complaint.getDescription(), complaint.getReporterName(), complaint.getCreatedAt(),
				complaint.getResult(), complaint.getResolvedAt(), pitch.getBusiness().getName(), pitch.getName(),
				toReview(complaint), toReply(complaint), toAd(complaint), otherPendingCount, replyPendingCount);
	}

	private ComplaintCardResponse toCard(Complaint complaint) {
		Booking booking = bookingOf(complaint);
		String text = switch (typeOf(complaint)) {
			case REVIEW -> complaint.getReview().getComment();
			case REPLY -> complaint.getReply().getText();
			case AD -> complaint.getAd().getNote();
		};
		return new ComplaintCardResponse(complaint.getId(), typeOf(complaint), complaint.getReason(),
				complaint.getReporterName(), complaint.getCreatedAt(), complaint.getResult(),
				complaint.getResolvedAt(), authorNameOf(complaint), text, booking.getPitch().getBusiness().getName(),
				complaint.getAd() == null ? null : booking.getStartsAt());
	}

	private ComplaintType typeOf(Complaint complaint) {
		if (complaint.getReview() != null) {
			return ComplaintType.REVIEW;
		}
		return complaint.getReply() != null ? ComplaintType.REPLY : ComplaintType.AD;
	}

	/** İçeriğin bağlı olduğu rezervasyon. */
	private Booking bookingOf(Complaint complaint) {
		return switch (typeOf(complaint)) {
			case REVIEW -> complaint.getReview().getBooking();
			case REPLY -> complaint.getReply().getReview().getBooking();
			case AD -> complaint.getAd().getBooking();
		};
	}

	/** Yorumu ve ilanı rezervasyonun oyuncusu yazmıştır. */
	private String authorNameOf(Complaint complaint) {
		Booking booking = bookingOf(complaint);
		ReviewReply reply = complaint.getReply();
		if (reply == null) {
			return booking.getPlayer().getFullName();
		}
		return reply.isBusinessReply() ? booking.getPitch().getBusiness().getName() : reply.getAuthor().getFullName();
	}

	/** Şikâyet edilen yorum veya şikâyet edilen cevabın yorumu. */
	private ReviewResponse toReview(Complaint complaint) {
		if (complaint.getAd() != null) {
			return null;
		}
		Review review = complaint.getReview() != null ? complaint.getReview() : complaint.getReply().getReview();
		return new ReviewResponse(review.getId(), review.getBooking().getPlayer().getFullName(),
				review.getCreatedAt(), review.getRating(), review.getComment(), false, false, List.of());
	}

	private ReviewReplyResponse toReply(Complaint complaint) {
		ReviewReply reply = complaint.getReply();
		return reply == null ? null : new ReviewReplyResponse(reply.getId(), authorNameOf(complaint),
				reply.isBusinessReply(), reply.getCreatedAt(), reply.getText(), false, false);
	}

	private ComplaintAdResponse toAd(Complaint complaint) {
		PlayerAd ad = complaint.getAd();
		return ad == null ? null : new ComplaintAdResponse(authorNameOf(complaint), ad.getNote(), adService.card(ad));
	}

	// Sonuçlandırma

	@Override
	@Transactional
	public void reject(Long complaintId) {
		resolve(List.of(lockPending(complaintId)), ComplaintResult.REJECTED, clock.instant());
	}

	@Override
	@Transactional
	public ContentRemovalResponse removeContent(Long complaintId) {
		Complaint complaint = lockPending(complaintId);
		Instant now = clock.instant();
		List<Complaint> closing = new ArrayList<>(findPendingOfContent(complaint));
		switch (typeOf(complaint)) {
			case REVIEW -> {
				complaint.getReview().setRemovedAt(now);
				closing.addAll(complaintRepository.findPendingOfRepliesOf(complaint.getReview().getId()));
			}
			case REPLY -> complaint.getReply().setRemovedAt(now);
			case AD -> adClosingService.close(complaint.getAd(), AdCloseReason.REMOVED);
		}
		resolve(closing, ComplaintResult.CONTENT_REMOVED, now);
		return new ContentRemovalResponse(closing.stream().map(Complaint::getId).toList());
	}

	/**
	 * İçeriği kilitler, şikâyeti ondan sonra okur. Böylece aynı anda gelen ikinci karar ilkinin sonucunu, kaldırma da
	 * son anda gelen şikâyeti görür.
	 */
	private Complaint lockPending(Long complaintId) {
		LockTarget target = complaintRepository.findLockTarget(complaintId).orElseThrow(this::notFound);
		if (target.getAdId() != null) {
			playerAdRepository.lockById(target.getAdId()).orElseThrow(this::notFound);
		} else {
			reviewRepository.lockById(target.getReviewId()).orElseThrow(this::notFound);
		}
		Complaint complaint = complaintRepository.findById(complaintId).orElseThrow(this::notFound);
		if (complaint.getResult() != null) {
			throw new ConflictException(ErrorCode.COMPLAINT_ALREADY_RESOLVED);
		}
		return complaint;
	}

	/** Aynı yorumun, cevabın veya ilanın bekleyen şikâyetleri; verilen şikâyet de içindedir. */
	private List<Complaint> findPendingOfContent(Complaint complaint) {
		return switch (typeOf(complaint)) {
			case REVIEW -> complaintRepository.findPendingOfReview(complaint.getReview().getId());
			case REPLY -> complaintRepository.findPendingOfReply(complaint.getReply().getId());
			case AD -> complaintRepository.findPendingOfAd(complaint.getAd().getId());
		};
	}

	private void resolve(List<Complaint> complaints, ComplaintResult result, Instant now) {
		for (Complaint complaint : complaints) {
			complaint.setResult(result);
			complaint.setResolvedAt(now);
		}
	}

	private NotFoundException notFound() {
		return new NotFoundException(ErrorCode.NOT_FOUND);
	}

}
