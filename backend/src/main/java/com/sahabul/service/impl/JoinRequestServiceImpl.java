package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.ad.AdDetailResponse;
import com.sahabul.dto.ad.AdPositionResponse;
import com.sahabul.dto.ad.JoinRequestCardResponse;
import com.sahabul.dto.ad.JoinRequestCreateRequest;
import com.sahabul.entity.AdPosition;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.JoinRequest;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.PlayerAd;
import com.sahabul.entity.User;
import com.sahabul.enums.AdStatus;
import com.sahabul.enums.BookingStatus;
import com.sahabul.enums.JoinRequestStatus;
import com.sahabul.exception.BusinessRuleException;
import com.sahabul.exception.ConflictException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.ForbiddenException;
import com.sahabul.exception.NotFoundException;
import com.sahabul.exception.UnauthorizedException;
import com.sahabul.repository.AdPositionRepository;
import com.sahabul.repository.JoinRequestRepository;
import com.sahabul.repository.PlayerAdRepository;
import com.sahabul.repository.UserRepository;
import com.sahabul.service.event.JoinRequestAcceptedEvent;
import com.sahabul.service.event.JoinRequestReceivedEvent;
import com.sahabul.service.event.JoinRequestRejectedEvent;
import com.sahabul.service.event.ParticipantLeftEvent;
import com.sahabul.service.event.ParticipantRemovedEvent;
import com.sahabul.service.interfaces.IAdService;
import com.sahabul.service.interfaces.IJoinRequestService;
import com.sahabul.service.schedule.AdRule;
import com.sahabul.service.schedule.ReviewRule;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * İsteği veya kalan yeri değiştiren her işlem önce ilanı kilitler, isteği sonra okur: Hibernate aynı transaction'da
 * okuduğu kaydı yenilemez, kilit beklenirken değişen istek eski hâliyle görünürdü. Rezervasyon kilitlenmez, yalnız
 * okunur; iptal önce rezervasyonu, sonra ilanı kilitler ve ters sıra kilitlenmeye yol açardı.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class JoinRequestServiceImpl implements IJoinRequestService {

	/** İstekte işlemi yapabilecek taraf. */
	private enum Side {

		SENDER,
		AD_OWNER

	}

	private final IAdService adService;

	private final AdPositions adPositions;

	private final JoinRequestRepository joinRequestRepository;

	private final PlayerAdRepository playerAdRepository;

	private final AdPositionRepository adPositionRepository;

	private final UserRepository userRepository;

	private final ApplicationEventPublisher eventPublisher;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public PageResponse<JoinRequestCardResponse> listOwn(CurrentUser currentUser, PageQuery page) {
		Instant now = clock.instant();
		Instant lastEndedStart = now.minus(ReviewRule.MATCH_LENGTH);
		return PageResponse.of(joinRequestRepository
				.findOf(currentUser.userId(), AdRule.earliestMatch(now), lastEndedStart, page.toPageable())
				.map(request -> toCard(request, now)));
	}

	@Override
	public AdDetailResponse send(CurrentUser currentUser, Long adId, JoinRequestCreateRequest body) {
		User player = userRepository.lockActivePlayer(currentUser.userId())
				.orElseThrow(() -> new UnauthorizedException(ErrorCode.UNAUTHENTICATED));
		PlayerAd ad = playerAdRepository.lockById(adId).orElseThrow(this::notFound);
		User adOwner = ad.getBooking().getPlayer();
		if (adOwner.getId().equals(player.getId())) {
			throw new ForbiddenException(ErrorCode.ACCESS_DENIED);
		}
		if (joinRequestRepository.existsByAdIdAndPlayerId(adId, player.getId())) {
			throw new ConflictException(ErrorCode.ALREADY_REQUESTED);
		}
		if (AdRule.status(ad, clock.instant()) == AdStatus.CLOSED) {
			throw notFound();
		}
		AdPosition position = adPositionRepository.findById(body.positionId())
				.filter(row -> row.getAd().getId().equals(adId))
				.orElseThrow(this::notFound);
		requireRoom(position);

		JoinRequest request = new JoinRequest();
		request.setAd(ad);
		request.setAdPosition(position);
		request.setPlayer(player);
		setStatus(request, JoinRequestStatus.PENDING);
		joinRequestRepository.save(request);

		Pitch pitch = ad.getBooking().getPitch();
		eventPublisher.publishEvent(new JoinRequestReceivedEvent(adId, adOwner.getId(), pitch.getBusiness().getName(),
				pitch.getName(), ad.getBooking().getStartsAt()));
		return adService.detail(currentUser, adId);
	}

	@Override
	public AdDetailResponse withdraw(CurrentUser currentUser, Long requestId) {
		return change(currentUser, requestId, Side.SENDER, JoinRequestStatus.PENDING, JoinRequestStatus.WITHDRAWN,
				request -> {
					// Geri çekme bildirim doğurmaz
				});
	}

	@Override
	public AdDetailResponse leave(CurrentUser currentUser, Long requestId) {
		return change(currentUser, requestId, Side.SENDER, JoinRequestStatus.ACCEPTED, JoinRequestStatus.LEFT,
				request -> {
					PlayerAd ad = request.getAd();
					Booking booking = ad.getBooking();
					if (booking.getStatus() == BookingStatus.CANCELLED) {
						throw new ConflictException(ErrorCode.BOOKING_ALREADY_CANCELLED);
					}
					requireBeforeLastHour(booking);
					reopen(ad);
					Pitch pitch = booking.getPitch();
					eventPublisher.publishEvent(new ParticipantLeftEvent(ad.getId(), booking.getPlayer().getId(),
							pitch.getBusiness().getName(), pitch.getName(), booking.getStartsAt()));
				});
	}

	@Override
	public AdDetailResponse accept(CurrentUser currentUser, Long requestId) {
		return change(currentUser, requestId, Side.AD_OWNER, JoinRequestStatus.PENDING, JoinRequestStatus.ACCEPTED,
				request -> {
					requireRoom(request.getAdPosition());
					PlayerAd ad = request.getAd();
					// Kalan tek yeri bu kabul doldurur
					if (countOpenPlaces(ad) == 1) {
						ad.setStatus(AdStatus.FULL);
					}
					Booking booking = ad.getBooking();
					Pitch pitch = booking.getPitch();
					eventPublisher.publishEvent(new JoinRequestAcceptedEvent(ad.getId(), request.getPlayer().getId(),
							pitch.getBusiness().getName(), pitch.getName(), booking.getStartsAt()));
				});
	}

	@Override
	public AdDetailResponse reject(CurrentUser currentUser, Long requestId) {
		return change(currentUser, requestId, Side.AD_OWNER, JoinRequestStatus.PENDING, JoinRequestStatus.REJECTED,
				request -> {
					Booking booking = request.getAd().getBooking();
					Pitch pitch = booking.getPitch();
					eventPublisher.publishEvent(new JoinRequestRejectedEvent(request.getAd().getId(),
							request.getPlayer().getId(), pitch.getBusiness().getName(), pitch.getName(),
							booking.getStartsAt()));
				});
	}

	@Override
	public AdDetailResponse remove(CurrentUser currentUser, Long requestId) {
		return change(currentUser, requestId, Side.AD_OWNER, JoinRequestStatus.ACCEPTED, JoinRequestStatus.REMOVED,
				request -> {
					PlayerAd ad = request.getAd();
					if (ad.getStatus() == AdStatus.CLOSED) {
						throw new BusinessRuleException(ErrorCode.AD_CLOSED);
					}
					Booking booking = ad.getBooking();
					requireBeforeLastHour(booking);
					reopen(ad);
					Pitch pitch = booking.getPitch();
					eventPublisher.publishEvent(new ParticipantRemovedEvent(ad.getId(), request.getPlayer().getId(),
							pitch.getBusiness().getName(), pitch.getName(), booking.getStartsAt()));
				});
	}

	/**
	 * Beş durum geçişinin ortak yolu: ilanı kilitler, isteğin kime ait olduğuna ve durumuna bakar. {@code action}
	 * işlemin kendi kurallarını denetler ve bildirimini yayınlar; durum ondan sonra değişir. İstek zaten {@code to}
	 * durumundaysa {@code action} çalışmaz.
	 */
	private AdDetailResponse change(CurrentUser currentUser, Long requestId, Side side, JoinRequestStatus from,
			JoinRequestStatus to, Consumer<JoinRequest> action) {
		Long adId = joinRequestRepository.findAdId(requestId).orElseThrow(this::notFound);
		PlayerAd ad = playerAdRepository.lockById(adId).orElseThrow(this::notFound);
		JoinRequest request = joinRequestRepository.findById(requestId).orElseThrow(this::notFound);

		User allowed = side == Side.SENDER ? request.getPlayer() : ad.getBooking().getPlayer();
		if (!allowed.getId().equals(currentUser.userId())) {
			throw notFound();
		}
		JoinRequestStatus current = AdRule.status(request, clock.instant());
		if (current != to) {
			if (current != from) {
				throw new ConflictException(ErrorCode.JOIN_REQUEST_CHANGED);
			}
			action.accept(request);
			setStatus(request, to);
		}
		return adService.detail(currentUser, adId);
	}

	private void setStatus(JoinRequest request, JoinRequestStatus status) {
		request.setStatus(status);
		request.setStatusChangedAt(clock.instant());
	}

	private void requireRoom(AdPosition position) {
		long acceptedCount = joinRequestRepository.countByAdPositionIdAndStatus(position.getId(),
				JoinRequestStatus.ACCEPTED);
		if (acceptedCount >= position.getNeededCount()) {
			throw new ConflictException(ErrorCode.POSITION_FULL);
		}
	}

	private int countOpenPlaces(PlayerAd ad) {
		int openCount = 0;
		for (AdPositionResponse position : adPositions.of(List.of(ad.getId())).get(ad.getId())) {
			openCount += position.openCount();
		}
		return openCount;
	}

	private void requireBeforeLastHour(Booking booking) {
		if (AdRule.lastHour(booking.getStartsAt(), clock.instant())) {
			throw new BusinessRuleException(ErrorCode.LAST_HOUR);
		}
	}

	/** Yeri boşalan dolmuş ilan yeniden açılır; kapanmış ilan kapalı kalır (FR-54). */
	private void reopen(PlayerAd ad) {
		if (ad.getStatus() == AdStatus.FULL) {
			ad.setStatus(AdStatus.OPEN);
		}
	}

	private NotFoundException notFound() {
		return new NotFoundException(ErrorCode.NOT_FOUND);
	}

	private JoinRequestCardResponse toCard(JoinRequest request, Instant now) {
		Booking booking = request.getAd().getBooking();
		Pitch pitch = booking.getPitch();
		Business business = pitch.getBusiness();
		AdPosition position = request.getAdPosition();
		return new JoinRequestCardResponse(request.getId(), request.getAd().getId(), AdRule.status(request, now),
				booking.getStatus() == BookingStatus.CANCELLED, business.getName(), pitch.getName(),
				business.getDistrict().getName(), booking.getStartsAt(), position.getPosition(), position.getLevel());
	}

}
