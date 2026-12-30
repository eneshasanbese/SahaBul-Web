package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.booking.BookingDetailResponse;
import com.sahabul.dto.discovery.ReviewResponse;
import com.sahabul.dto.review.ReviewReplyRequest;
import com.sahabul.dto.review.ReviewRequest;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.Review;
import com.sahabul.entity.ReviewReply;
import com.sahabul.enums.BookingStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.exception.BusinessRuleException;
import com.sahabul.exception.ConflictException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.NotFoundException;
import com.sahabul.repository.BookingRepository;
import com.sahabul.repository.ReviewReplyRepository;
import com.sahabul.repository.ReviewRepository;
import com.sahabul.repository.UserRepository;
import com.sahabul.service.event.NewReviewEvent;
import com.sahabul.service.event.ReviewRepliedEvent;
import com.sahabul.service.interfaces.IBookingService;
import com.sahabul.service.interfaces.IBusinessAccessService;
import com.sahabul.service.interfaces.IPitchVisibilityService;
import com.sahabul.service.interfaces.IReviewService;
import com.sahabul.service.interfaces.IReviewWritingService;
import com.sahabul.service.schedule.ReviewRule;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Okumadan ayrıdır: rezervasyon ayrıntısı yorum okumayı, yorum yazma da rezervasyon ayrıntısını kullanır. */
@Service
@RequiredArgsConstructor
@Transactional
public class ReviewWritingServiceImpl implements IReviewWritingService {

	private final IBookingService bookingService;

	private final IReviewService reviewService;

	private final IPitchVisibilityService pitchVisibilityService;

	private final IBusinessAccessService businessAccessService;

	private final BookingRepository bookingRepository;

	private final ReviewRepository reviewRepository;

	private final ReviewReplyRepository reviewReplyRepository;

	private final UserRepository userRepository;

	private final ApplicationEventPublisher eventPublisher;

	private final Clock clock;

	@Override
	public BookingDetailResponse review(CurrentUser currentUser, Long bookingId, ReviewRequest request) {
		// Ödenmemiş veya boşalmış ayırma rezervasyon değildir
		Booking booking = bookingRepository.lockOwn(bookingId, currentUser.userId())
				.filter(found -> found.getStatus() == BookingStatus.CONFIRMED
						|| found.getStatus() == BookingStatus.CANCELLED)
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
		if (!ReviewRule.canReview(booking, clock.instant())) {
			throw new BusinessRuleException(ErrorCode.REVIEW_NOT_ALLOWED);
		}
		if (reviewRepository.existsByBookingId(bookingId)) {
			throw new ConflictException(ErrorCode.ALREADY_REVIEWED);
		}

		Review review = new Review();
		review.setBooking(booking);
		review.setRating(request.rating());
		review.setComment(request.comment());
		reviewRepository.save(review);

		Pitch pitch = booking.getPitch();
		eventPublisher.publishEvent(
				new NewReviewEvent(review.getId(), pitch.getBusiness().getOwner().getId(), pitch.getName()));
		return bookingService.detail(currentUser, bookingId);
	}

	@Override
	public ReviewResponse reply(CurrentUser currentUser, Long reviewId, ReviewReplyRequest request) {
		Review review = reviewRepository.lockVisible(reviewId)
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
		Long pitchId = review.getBooking().getPitch().getId();
		if (currentUser.role() == UserRole.OWNER) {
			businessAccessService.requirePitch(currentUser, pitchId);
		} else {
			pitchVisibilityService.requireVisible(pitchId);
		}
		if (!isLastReply(currentUser, reviewId, request.text())) {
			saveReply(currentUser, review, request.text());
		}
		return reviewService.toResponse(currentUser, review);
	}

	private boolean isLastReply(CurrentUser currentUser, Long reviewId, String text) {
		return reviewReplyRepository
				.findFirstByReviewIdAndAuthorIdAndRemovedAtIsNullOrderByIdDesc(reviewId, currentUser.userId())
				.filter(lastReply -> lastReply.getText().equals(text))
				.isPresent();
	}

	private void saveReply(CurrentUser currentUser, Review review, String text) {
		ReviewReply reply = new ReviewReply();
		reply.setReview(review);
		reply.setAuthor(userRepository.findById(currentUser.userId()).orElseThrow());
		reply.setBusinessReply(currentUser.role() == UserRole.OWNER);
		reply.setText(text);
		reviewReplyRepository.save(reply);

		Long reviewerId = review.getBooking().getPlayer().getId();
		if (!reviewerId.equals(currentUser.userId())) {
			Pitch pitch = review.getBooking().getPitch();
			eventPublisher.publishEvent(new ReviewRepliedEvent(review.getId(), reviewerId,
					pitch.getBusiness().getName(), pitch.getName()));
		}
	}

}
