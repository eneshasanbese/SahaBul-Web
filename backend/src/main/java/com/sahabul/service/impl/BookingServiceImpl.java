package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.ad.BookingAdResponse;
import com.sahabul.dto.booking.BookingCardResponse;
import com.sahabul.dto.booking.BookingDetailResponse;
import com.sahabul.dto.booking.BookingDetailResponse.Cancellation;
import com.sahabul.dto.booking.BookingDetailResponse.Customer;
import com.sahabul.dto.booking.BookingDetailResponse.RefundInfo;
import com.sahabul.dto.booking.BookingTab;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.District;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.Review;
import com.sahabul.entity.User;
import com.sahabul.enums.BookingSource;
import com.sahabul.enums.BookingStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.NotFoundException;
import com.sahabul.repository.BookingRepository;
import com.sahabul.repository.RefundRepository;
import com.sahabul.repository.ReviewRepository;
import com.sahabul.service.interfaces.IAdService;
import com.sahabul.service.interfaces.IBookingService;
import com.sahabul.service.interfaces.IBusinessAccessService;
import com.sahabul.service.interfaces.IReviewService;
import com.sahabul.service.schedule.AdRule;
import com.sahabul.service.schedule.CancellationRule;
import com.sahabul.service.schedule.ReviewRule;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BookingServiceImpl implements IBookingService {

	private final IBusinessAccessService businessAccessService;

	private final IReviewService reviewService;

	private final IAdService adService;

	private final BookingRepository bookingRepository;

	private final RefundRepository refundRepository;

	private final ReviewRepository reviewRepository;

	private final Clock clock;

	@Override
	public PageResponse<BookingCardResponse> list(CurrentUser currentUser, BookingTab tab, PageQuery page) {
		Long playerId = currentUser.userId();
		Instant lastEndedStart = clock.instant().minus(ReviewRule.MATCH_LENGTH);
		Pageable pageable = page.toPageable();
		Page<Booking> bookings = switch (tab) {
			case UPCOMING -> bookingRepository.findUpcomingOf(playerId, lastEndedStart, pageable);
			case PAST -> bookingRepository.findPastOf(playerId, lastEndedStart, pageable);
			case CANCELLED -> bookingRepository.findCancelledOf(playerId, pageable);
		};
		List<Long> bookingIds = bookings.map(Booking::getId).getContent();
		Map<Long, Review> reviews = new HashMap<>();
		for (Review review : reviewRepository.findOfBookings(bookingIds)) {
			reviews.put(review.getBooking().getId(), review);
		}
		Map<Long, BookingAdResponse> ads = tab == BookingTab.UPCOMING ? adService.activeAds(bookingIds) : Map.of();
		return PageResponse.of(bookings
				.map(booking -> toCard(booking, reviews.get(booking.getId()), ads.get(booking.getId()))));
	}

	@Override
	public BookingDetailResponse detail(CurrentUser currentUser, Long bookingId) {
		Booking booking = bookingRepository.findDetail(bookingId)
				.filter(found -> found.getStatus() == BookingStatus.CONFIRMED
						|| found.getStatus() == BookingStatus.CANCELLED)
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
		requireAccess(currentUser, booking);
		return toDetail(currentUser, booking);
	}

	private void requireAccess(CurrentUser currentUser, Booking booking) {
		if (currentUser.role() != UserRole.PLAYER) {
			businessAccessService.requireCalendar(currentUser, booking.getPitch().getId());
			return;
		}
		// Telefon rezervasyonunun oyuncusu yoktur
		User player = booking.getPlayer();
		if (player == null || !player.getId().equals(currentUser.userId())) {
			throw new NotFoundException(ErrorCode.NOT_FOUND);
		}
	}

	/** {@code review}: rezervasyonun yorumu, kaldırılmış olsa da. Yorum da ilan da yoksa null'dır. */
	private BookingCardResponse toCard(Booking booking, Review review, BookingAdResponse ad) {
		Pitch pitch = booking.getPitch();
		Business business = pitch.getBusiness();
		return new BookingCardResponse(booking.getId(), business.getName(), pitch.getName(),
				business.getDistrict().getName(), booking.getStartsAt(), booking.getPrice(),
				booking.getCancelledByRole(), isVisible(review) ? review.getRating() : null,
				isReviewable(booking, review), ad == null ? null : ad.status());
	}

	private boolean isVisible(Review review) {
		return review != null && review.getRemovedAt() == null;
	}

	/** Kaldırılmış yorum da hakkı bitirir (FR-63). */
	private boolean isReviewable(Booking booking, Review review) {
		return review == null && ReviewRule.canReview(booking, clock.instant());
	}

	private BookingDetailResponse toDetail(CurrentUser currentUser, Booking booking) {
		boolean forPlayer = currentUser.role() == UserRole.PLAYER;
		Pitch pitch = booking.getPitch();
		Business business = pitch.getBusiness();
		District district = business.getDistrict();
		Instant now = clock.instant();
		boolean started = !booking.getStartsAt().isAfter(now);
		boolean ended = ReviewRule.matchEnded(booking.getStartsAt(), now);
		boolean inTime = forPlayer ? CancellationRule.playerCanCancel(booking.getStartsAt(), now) : !started;
		boolean cancellable = booking.getStatus() == BookingStatus.CONFIRMED && inTime;
		Review review = reviewRepository.findOfBookings(List.of(booking.getId())).stream().findFirst().orElse(null);
		BookingAdResponse ad = forPlayer ? adService.activeAds(List.of(booking.getId())).get(booking.getId()) : null;
		boolean adAllowed = forPlayer && ad == null && booking.getStatus() == BookingStatus.CONFIRMED
				&& AdRule.inTime(booking.getStartsAt(), now);
		return new BookingDetailResponse(booking.getId(), booking.getStatus(), booking.getSource(),
				booking.getStartsAt(), booking.getPrice(), pitch.getId(), business.getName(), pitch.getName(),
				district.getName(), district.getProvince().getName(), business.getAddress(), started, ended,
				cancellable, forPlayer ? null : customer(booking), cancellation(booking, forPlayer),
				forPlayer ? refund(booking) : null,
				forPlayer && isVisible(review) ? reviewService.toResponse(currentUser, review) : null,
				forPlayer && isReviewable(booking, review), ad, adAllowed);
	}

	private Customer customer(Booking booking) {
		if (booking.getSource() == BookingSource.PHONE) {
			return new Customer(booking.getCustomerName(), booking.getCustomerPhone(), booking.getCreatedByName());
		}
		User player = booking.getPlayer();
		return new Customer(player.getFullName(), player.getPhone(), null);
	}

	/** İşletmede kimin iptal ettiği oyuncuya gösterilmez; yalnız rolü bildirilir. */
	private Cancellation cancellation(Booking booking, boolean forPlayer) {
		if (booking.getStatus() != BookingStatus.CANCELLED) {
			return null;
		}
		return new Cancellation(booking.getCancelledAt(), booking.getCancelledByRole(),
				forPlayer ? null : booking.getCancelledByName(), booking.getCancelReason());
	}

	private RefundInfo refund(Booking booking) {
		if (booking.getStatus() != BookingStatus.CANCELLED) {
			return null;
		}
		return refundRepository.findByBookingId(booking.getId())
				.map(refund -> new RefundInfo(refund.getAmount(), refund.getCreatedAt()))
				.orElse(null);
	}

}
