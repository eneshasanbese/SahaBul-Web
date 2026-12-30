package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.booking.PaymentRequest;
import com.sahabul.dto.booking.PaymentResponse;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Payment;
import com.sahabul.entity.Pitch;
import com.sahabul.enums.BookingStatus;
import com.sahabul.enums.DeclineReason;
import com.sahabul.enums.PaymentStatus;
import com.sahabul.exception.BusinessRuleException;
import com.sahabul.exception.ConflictException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.NotFoundException;
import com.sahabul.repository.BookingRepository;
import com.sahabul.repository.EmployeeRepository;
import com.sahabul.repository.PaymentRepository;
import com.sahabul.service.event.BookingConfirmedEvent;
import com.sahabul.service.event.NewBookingEvent;
import com.sahabul.service.interfaces.IPaymentService;
import com.sahabul.service.payment.TestCards;
import com.sahabul.service.schedule.CancellationRule;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * İki metot da önce rezervasyonu kilitler. Böylece aynı rezervasyona gelen istekler sıraya girer ve sonuç
 * sorma, süren ödemenin bitmesini bekler.
 */
@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements IPaymentService {

	private final BookingRepository bookingRepository;

	private final PaymentRepository paymentRepository;

	private final EmployeeRepository employeeRepository;

	private final ApplicationEventPublisher eventPublisher;

	private final Clock clock;

	@Override
	@Transactional
	public PaymentResponse pay(CurrentUser currentUser, Long bookingId, PaymentRequest request) {
		Booking booking = lockOwn(currentUser, bookingId);
		Optional<Payment> firstPayment = paymentRepository.findByRequestId(request.requestId());
		if (firstPayment.isPresent()) {
			if (!belongsTo(firstPayment.get(), bookingId)) {
				throw new ConflictException(ErrorCode.CONFLICT);
			}
			return toResponse(firstPayment.get());
		}

		requirePayable(booking, Boolean.TRUE.equals(request.nonRefundableAccepted()));
		Payment payment = savePayment(booking, request);
		if (payment.getStatus() == PaymentStatus.SUCCEEDED) {
			booking.setStatus(BookingStatus.CONFIRMED);
			publishConfirmation(booking);
		}
		return toResponse(payment);
	}

	@Override
	@Transactional
	public PaymentResponse result(CurrentUser currentUser, Long bookingId, UUID requestId) {
		lockOwn(currentUser, bookingId);
		return paymentRepository.findByRequestId(requestId)
				.filter(payment -> belongsTo(payment, bookingId))
				.map(this::toResponse)
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
	}

	private Booking lockOwn(CurrentUser currentUser, Long bookingId) {
		return bookingRepository.lockOwn(bookingId, currentUser.userId())
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
	}

	/** Maçın başlayıp başlamadığına bakılmaz; ayırmanın süresi dolmadıysa ödenir (FR-28). */
	private void requirePayable(Booking booking, boolean nonRefundableAccepted) {
		Instant now = clock.instant();
		if (booking.getStatus() == BookingStatus.CONFIRMED) {
			throw new ConflictException(ErrorCode.BOOKING_ALREADY_PAID);
		}
		if (booking.getStatus() != BookingStatus.HELD || !booking.getHoldExpiresAt().isAfter(now)) {
			throw new ConflictException(ErrorCode.HOLD_EXPIRED);
		}
		if (!nonRefundableAccepted && !CancellationRule.playerCanCancel(booking.getStartsAt(), now)) {
			throw new BusinessRuleException(ErrorCode.NON_REFUNDABLE_NOT_ACCEPTED);
		}
	}

	/** Kart bilgisi kaydedilmez; numaradan yalnız sonuç çıkarılır (FR-39). */
	private Payment savePayment(Booking booking, PaymentRequest request) {
		Optional<DeclineReason> declineReason = TestCards.decline(request.cardNumber());
		Payment payment = new Payment();
		payment.setBooking(booking);
		payment.setRequestId(request.requestId());
		payment.setAmount(booking.getPrice());
		payment.setStatus(declineReason.isEmpty() ? PaymentStatus.SUCCEEDED : PaymentStatus.DECLINED);
		payment.setDeclineReason(declineReason.orElse(null));
		return paymentRepository.save(payment);
	}

	private void publishConfirmation(Booking booking) {
		Pitch pitch = booking.getPitch();
		Business business = pitch.getBusiness();
		eventPublisher.publishEvent(new BookingConfirmedEvent(booking.getId(), booking.getPlayer().getId(),
				business.getName(), pitch.getName(), booking.getStartsAt()));

		List<Long> staffIds = new ArrayList<>(employeeRepository.currentUserIds(business.getId()));
		staffIds.add(business.getOwner().getId());
		eventPublisher.publishEvent(
				new NewBookingEvent(booking.getId(), staffIds, pitch.getName(), booking.getStartsAt()));
	}

	private boolean belongsTo(Payment payment, Long bookingId) {
		return payment.getBooking().getId().equals(bookingId);
	}

	private PaymentResponse toResponse(Payment payment) {
		return new PaymentResponse(payment.getStatus(), payment.getDeclineReason());
	}

}
