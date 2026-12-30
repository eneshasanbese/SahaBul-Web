package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.discovery.PitchReviewsResponse;
import com.sahabul.dto.discovery.ReviewReplyResponse;
import com.sahabul.dto.discovery.ReviewResponse;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.Review;
import com.sahabul.entity.ReviewReply;
import com.sahabul.enums.UserRole;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.NotFoundException;
import com.sahabul.repository.PitchRepository;
import com.sahabul.repository.ReviewReplyRepository;
import com.sahabul.repository.ReviewRepository;
import com.sahabul.repository.ReviewRepository.Rating;
import com.sahabul.service.interfaces.IBusinessAccessService;
import com.sahabul.service.interfaces.IPitchVisibilityService;
import com.sahabul.service.interfaces.IReviewService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReviewServiceImpl implements IReviewService {

	private final IPitchVisibilityService pitchVisibilityService;

	private final IBusinessAccessService businessAccessService;

	private final PitchRepository pitchRepository;

	private final ReviewRepository reviewRepository;

	private final ReviewReplyRepository reviewReplyRepository;

	@Override
	public PitchReviewsResponse list(CurrentUser currentUser, Long pitchId, PageQuery page) {
		Pitch pitch = pitchRepository.findWithBusiness(List.of(pitchId)).stream().findFirst()
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
		if (!pitchVisibilityService.isVisible(pitch)) {
			requireOwnPitch(currentUser, pitchId);
		}
		Rating rating = reviewRepository.ratings(List.of(pitchId)).stream().findFirst().orElse(null);
		Page<Review> reviews = reviewRepository.findVisible(pitchId, page.toPageable());
		PageResponse<ReviewResponse> items = PageResponse.of(new PageImpl<>(toResponses(reviews.getContent(), pitch),
				page.toPageable(), reviews.getTotalElements()));
		return new PitchReviewsResponse(pitch.getBusiness().getName(), pitch.getName(),
				rating == null ? null : rating.getAverageRating(), rating == null ? 0 : rating.getReviewCount(), items);
	}

	@Override
	public List<ReviewResponse> latest(Pitch pitch, int count) {
		return toResponses(reviewRepository.findVisible(pitch.getId(), PageRequest.of(0, count)).getContent(), pitch);
	}

	@Override
	public ReviewResponse toResponse(Review review) {
		return toResponses(List.of(review), review.getBooking().getPitch()).getFirst();
	}

	/** Sahip ve çalışan dışındakiler için görünmeyen saha yok sayılır. */
	private void requireOwnPitch(CurrentUser currentUser, Long pitchId) {
		if (currentUser == null || currentUser.role() != UserRole.OWNER && currentUser.role() != UserRole.EMPLOYEE) {
			throw new NotFoundException(ErrorCode.NOT_FOUND);
		}
		businessAccessService.requirePitch(currentUser, pitchId);
	}

	/** Cevaplar bütün yorumlar için tek sorguyla okunur. */
	private List<ReviewResponse> toResponses(List<Review> reviews, Pitch pitch) {
		String businessName = pitch.getBusiness().getName();
		Map<Long, List<ReviewReplyResponse>> replies = new HashMap<>();
		for (ReviewReply reply : reviewReplyRepository.findVisible(reviews.stream().map(Review::getId).toList())) {
			String authorName = reply.isBusinessReply() ? businessName : reply.getAuthor().getFullName();
			replies.computeIfAbsent(reply.getReview().getId(), reviewId -> new ArrayList<>())
					.add(new ReviewReplyResponse(reply.getId(), authorName, reply.isBusinessReply(),
							reply.getCreatedAt(), reply.getText()));
		}
		return reviews.stream()
				.map(review -> new ReviewResponse(review.getId(), review.getBooking().getPlayer().getFullName(),
						review.getCreatedAt(), review.getRating(), review.getComment(),
						replies.getOrDefault(review.getId(), List.of())))
				.toList();
	}

}
