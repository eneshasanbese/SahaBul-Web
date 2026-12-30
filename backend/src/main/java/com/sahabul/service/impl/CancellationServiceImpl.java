package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.booking.BookingDetailResponse;
import com.sahabul.dto.booking.CancellationRequest;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Payment;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.Refund;
import com.sahabul.entity.User;
import com.sahabul.enums.BookingSource;
import com.sahabul.enums.BookingStatus;
import com.sahabul.enums.UserRole;
import com.sahabul.exception.BusinessRuleException;
import com.sahabul.exception.ConflictException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.NotFoundException;
import com.sahabul.repository.BookingRepository;
import com.sahabul.repository.EmployeeRepository;
import com.sahabul.repository.PaymentRepository;
import com.sahabul.repository.RefundRepository;
import com.sahabul.repository.UserRepository;
import com.sahabul.service.event.BookingCancelledEvent;
import com.sahabul.service.event.BusinessBookingCancelledEvent;
import com.sahabul.service.event.RefundIssuedEvent;
import com.sahabul.service.interfaces.IAdClosingService;
import com.sahabul.service.interfaces.IBookingService;
import com.sahabul.service.interfaces.IBusinessAccessService;
import com.sahabul.service.interfaces.ICancellationService;
import com.sahabul.service.schedule.CancellationRule;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Rezervasyon kilitlenmeden önce okunmaz: Hibernate aynı transaction'da okuduğu kaydı kilitlerken yenilemez,
 * aynı anda gelen ikinci iptal eski durumu görürdü.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class CancellationServiceImpl implements ICancellationService {

	private final IBookingService bookingService;

	private final IAdClosingService adClosingService;

	private final IBusinessAccessService businessAccessService;

	private final BookingRepository bookingRepository;

	private final PaymentRepository paymentRepository;

	private final RefundRepository refundRepository;

	private final UserRepository userRepository;

	private final EmployeeRepository employeeRepository;

	private final ApplicationEventPublisher eventPublisher;

	private final Clock clock;

	@Override
	public BookingDetailResponse cancelOwn(CurrentUser currentUser, Long bookingId) {
		Booking booking = bookingRepository.lockOwn(bookingId, currentUser.userId())
				.filter(this::isBooking)
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
		requireNotCancelled(booking);
		Instant now = clock.instant();
		if (!CancellationRule.playerCanCancel(booking.getStartsAt(), now)) {
			throw new BusinessRuleException(ErrorCode.CANCEL_WINDOW_CLOSED);
		}
		return cancel(currentUser, booking, null, now);
	}

	@Override
	public BookingDetailResponse cancelByStaff(CurrentUser currentUser, Long bookingId, CancellationRequest request) {
		Booking booking = bookingRepository.lockById(bookingId)
				.filter(this::isBooking)
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
		businessAccessService.requireCalendar(currentUser, booking.getPitch().getId());
		requireNotCancelled(booking);
		Instant now = clock.instant();
		if (!booking.getStartsAt().isAfter(now)) {
			throw new BusinessRuleException(ErrorCode.MATCH_STARTED);
		}
		return cancel(currentUser, booking, request.reason(), now);
	}

	/** Ödenmemiş veya boşalmış ayırma rezervasyon değildir. */
	private boolean isBooking(Booking booking) {
		return booking.getStatus() == BookingStatus.CONFIRMED || booking.getStatus() == BookingStatus.CANCELLED;
	}

	private void requireNotCancelled(Booking booking) {
		if (booking.getStatus() == BookingStatus.CANCELLED) {
			throw new ConflictException(ErrorCode.BOOKING_ALREADY_CANCELLED);
		}
	}

	private BookingDetailResponse cancel(CurrentUser currentUser, Booking booking, String reason, Instant now) {
		User user = userRepository.findById(currentUser.userId()).orElseThrow();
		booking.setStatus(BookingStatus.CANCELLED);
		booking.setCancelledAt(now);
		booking.setCancelledByUser(user);
		booking.setCancelledByName(user.getFullName());
		booking.setCancelledByRole(currentUser.role());
		booking.setCancelReason(reason);
		adClosingService.bookingCancelled(booking.getId());

		// Telefon rezervasyonu tesiste ödenir; iadesi ve bildirim gidecek oyuncusu yoktur
		if (booking.getSource() == BookingSource.APP) {
			Refund refund = saveRefund(booking, now);
			notifyPlayer(booking, refund, currentUser.role());
		}
		if (currentUser.role() == UserRole.PLAYER || currentUser.role() == UserRole.ADMIN) {
			notifyBusiness(booking);
		}
		return bookingService.detail(currentUser, booking.getId());
	}

	/** Tutar sahanın veya rezervasyonun fiyatından değil, alınan ödemeden okunur. */
	private Refund saveRefund(Booking booking, Instant now) {
		Payment payment = paymentRepository.findSucceeded(booking.getId()).orElseThrow();
		Refund refund = new Refund();
		refund.setPayment(payment);
		refund.setAmount(payment.getAmount());
		refund.setCreatedAt(now);
		return refundRepository.save(refund);
	}

	/** Kendi iptalini bilen oyuncuya yalnız iade bildirilir. */
	private void notifyPlayer(Booking booking, Refund refund, UserRole cancelledByRole) {
		Long playerId = booking.getPlayer().getId();
		if (cancelledByRole != UserRole.PLAYER) {
			Pitch pitch = booking.getPitch();
			eventPublisher.publishEvent(new BookingCancelledEvent(booking.getId(), playerId,
					pitch.getBusiness().getName(), pitch.getName(), booking.getStartsAt()));
		}
		eventPublisher.publishEvent(new RefundIssuedEvent(booking.getId(), playerId, refund.getAmount()));
	}

	private void notifyBusiness(Booking booking) {
		Pitch pitch = booking.getPitch();
		Business business = pitch.getBusiness();
		List<Long> staffIds = new ArrayList<>(employeeRepository.currentUserIds(business.getId()));
		staffIds.add(business.getOwner().getId());
		eventPublisher.publishEvent(new BusinessBookingCancelledEvent(booking.getId(), staffIds, pitch.getName(),
				booking.getStartsAt()));
	}

}
