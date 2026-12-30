package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.ad.AdCardResponse;
import com.sahabul.dto.ad.AdDetailResponse;
import com.sahabul.dto.ad.AdPositionRequest;
import com.sahabul.dto.ad.AdPositionResponse;
import com.sahabul.dto.ad.AdRequest;
import com.sahabul.dto.ad.AdSearchQuery;
import com.sahabul.dto.ad.BookingAdResponse;
import com.sahabul.dto.ad.MyJoinRequestResponse;
import com.sahabul.dto.ad.ParticipantResponse;
import com.sahabul.dto.ad.PendingJoinRequestResponse;
import com.sahabul.entity.AdPosition;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.District;
import com.sahabul.entity.JoinRequest;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.PlayerAd;
import com.sahabul.entity.User;
import com.sahabul.enums.AdCloseReason;
import com.sahabul.enums.AdStatus;
import com.sahabul.enums.BookingStatus;
import com.sahabul.enums.JoinRequestStatus;
import com.sahabul.exception.BusinessRuleException;
import com.sahabul.exception.ConflictException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.NotFoundException;
import com.sahabul.exception.UnauthorizedException;
import com.sahabul.repository.AdPositionRepository;
import com.sahabul.repository.BookingRepository;
import com.sahabul.repository.ComplaintRepository;
import com.sahabul.repository.JoinRequestRepository;
import com.sahabul.repository.JoinRequestRepository.RequestCount;
import com.sahabul.repository.PlayerAdRepository;
import com.sahabul.repository.UserRepository;
import com.sahabul.service.interfaces.IAdClosingService;
import com.sahabul.service.interfaces.IAdService;
import com.sahabul.service.schedule.AdRule;
import com.sahabul.service.schedule.ReviewRule;
import com.sahabul.util.TurkeyTime;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Kilit sırası: önce oyuncu, sonra rezervasyon, en son ilan. Kilitlenecek kayıt önceden okunmaz. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdServiceImpl implements IAdService {

	private final IAdClosingService adClosingService;

	private final AdPositions adPositions;

	private final PlayerAdRepository playerAdRepository;

	private final AdPositionRepository adPositionRepository;

	private final JoinRequestRepository joinRequestRepository;

	private final BookingRepository bookingRepository;

	private final ComplaintRepository complaintRepository;

	private final UserRepository userRepository;

	private final Clock clock;

	@Override
	public PageResponse<AdCardResponse> search(CurrentUser currentUser, AdSearchQuery query, PageQuery page) {
		Instant now = clock.instant();
		LocalDate date = query.date();
		Instant from = date == null ? null : TurkeyTime.at(date, 0);
		Instant to = date == null ? null : TurkeyTime.at(date.plusDays(1), 0);
		Page<Long> ids = playerAdRepository.search(currentUser.userId(), AdRule.earliestMatch(now), query.provinceId(),
				query.districtId(), from, to, query.position(), query.level(), page.toPageable());

		Map<Long, PlayerAd> ads = new HashMap<>();
		for (PlayerAd ad : playerAdRepository.findWithPlace(ids.getContent())) {
			ads.put(ad.getId(), ad);
		}
		Map<Long, List<AdPositionResponse>> positions = adPositions.of(ids.getContent());
		return PageResponse.of(ids.map(id -> toCard(ads.get(id), now, null, positions.get(id))));
	}

	@Override
	public PageResponse<AdCardResponse> listOwn(CurrentUser currentUser, PageQuery page) {
		Instant now = clock.instant();
		Page<PlayerAd> ads = playerAdRepository.findOf(currentUser.userId(), AdRule.earliestMatch(now),
				page.toPageable());
		List<Long> ids = ads.map(PlayerAd::getId).getContent();

		Map<Long, Integer> pendingCounts = new HashMap<>();
		for (RequestCount count : joinRequestRepository.countPendingByAd(ids)) {
			pendingCounts.put(count.getId(), count.getTotal());
		}
		Map<Long, List<AdPositionResponse>> positions = adPositions.of(ids);
		return PageResponse.of(ads.map(ad -> {
			// Süresi geçen ilanın istekleri tabloda beklemede kalabilir; yine de düşmüş sayılır
			boolean closed = AdRule.status(ad, now) == AdStatus.CLOSED;
			int pendingCount = closed ? 0 : pendingCounts.getOrDefault(ad.getId(), 0);
			return toCard(ad, now, pendingCount, positions.get(ad.getId()));
		}));
	}

	@Override
	public AdDetailResponse detail(CurrentUser currentUser, Long adId) {
		PlayerAd ad = playerAdRepository.findDetail(adId)
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
		Booking booking = ad.getBooking();
		User owner = booking.getPlayer();
		boolean own = owner.getId().equals(currentUser.userId());
		Instant now = clock.instant();
		AdStatus status = AdRule.status(ad, now);
		// İlan sahibinin kendi ilanına isteği olamaz
		JoinRequest ownRequest = own ? null
				: joinRequestRepository.findByAdIdAndPlayerId(adId, currentUser.userId()).orElse(null);
		if (!own && status == AdStatus.CLOSED && ownRequest == null) {
			throw new NotFoundException(ErrorCode.NOT_FOUND);
		}
		List<JoinRequest> requests = own
				? joinRequestRepository.findOfAd(adId, List.of(JoinRequestStatus.PENDING, JoinRequestStatus.ACCEPTED))
				: List.of();
		boolean complained = !own && complaintRepository.existsByReporterIdAndAdId(currentUser.userId(), adId);
		Pitch pitch = booking.getPitch();
		Business business = pitch.getBusiness();
		District district = business.getDistrict();
		Instant startsAt = booking.getStartsAt();
		return new AdDetailResponse(adId, own, owner.getFullName(), status, own ? ad.getCloseReason() : null,
				business.getName(), pitch.getName(), district.getName(), district.getProvince().getName(), startsAt,
				AdRule.lastHour(startsAt, now), !startsAt.isAfter(now), ReviewRule.matchEnded(startsAt, now),
				ad.getNote(), adPositions.of(List.of(adId)).get(adId),
				ownRequest == null ? null : toMyRequest(ownRequest, booking, now),
				own ? toPendingRequests(requests, now) : null, own ? toParticipants(requests) : null,
				own ? joinRequestRepository.countByAdId(adId) : null,
				!complained && ComplaintRule.allows(currentUser, ad), complained);
	}

	/** İlan sahibinin telefonu yalnız kabul edilmiş oyuncuya verilir (FR-53). */
	private MyJoinRequestResponse toMyRequest(JoinRequest request, Booking booking, Instant now) {
		boolean accepted = request.getStatus() == JoinRequestStatus.ACCEPTED;
		return new MyJoinRequestResponse(request.getId(), request.getAdPosition().getId(), AdRule.status(request, now),
				request.getCreatedAt(), booking.getStatus() == BookingStatus.CANCELLED,
				accepted ? booking.getPlayer().getPhone() : null);
	}

	/** Süresi geçen ilanın istekleri tabloda beklemede kalsa da düşmüş sayılır ve listelenmez. */
	private List<PendingJoinRequestResponse> toPendingRequests(List<JoinRequest> requests, Instant now) {
		List<PendingJoinRequestResponse> pendingRequests = new ArrayList<>();
		for (JoinRequest request : requests) {
			if (AdRule.status(request, now) == JoinRequestStatus.PENDING) {
				pendingRequests.add(new PendingJoinRequestResponse(request.getId(), request.getAdPosition().getId(),
						request.getPlayer().getFullName()));
			}
		}
		return pendingRequests;
	}

	private List<ParticipantResponse> toParticipants(List<JoinRequest> requests) {
		List<ParticipantResponse> participants = new ArrayList<>();
		for (JoinRequest request : requests) {
			if (request.getStatus() == JoinRequestStatus.ACCEPTED) {
				participants.add(new ParticipantResponse(request.getId(), request.getAdPosition().getId(),
						request.getPlayer().getFullName(), request.getPlayer().getPhone()));
			}
		}
		return participants;
	}

	@Override
	@Transactional
	public AdDetailResponse open(CurrentUser currentUser, AdRequest request) {
		userRepository.lockActivePlayer(currentUser.userId())
				.orElseThrow(() -> new UnauthorizedException(ErrorCode.UNAUTHENTICATED));
		Booking booking = bookingRepository.lockOwn(request.bookingId(), currentUser.userId())
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
		requireAdAllowed(booking);

		PlayerAd ad = new PlayerAd();
		ad.setBooking(booking);
		ad.setNote(request.note());
		ad.setStatus(AdStatus.OPEN);
		playerAdRepository.save(ad);
		for (AdPositionRequest position : request.positions()) {
			savePosition(ad, position);
		}
		return detail(currentUser, ad.getId());
	}

	private void requireAdAllowed(Booking booking) {
		if (booking.getStatus() == BookingStatus.CANCELLED) {
			throw new ConflictException(ErrorCode.BOOKING_ALREADY_CANCELLED);
		}
		// Ödenmemiş veya boşalmış ayırma rezervasyon değildir
		if (booking.getStatus() != BookingStatus.CONFIRMED) {
			throw new NotFoundException(ErrorCode.NOT_FOUND);
		}
		if (!AdRule.inTime(booking.getStartsAt(), clock.instant())) {
			throw new BusinessRuleException(ErrorCode.AD_WINDOW_CLOSED);
		}
		if (playerAdRepository.existsNotClosed(booking.getId())) {
			throw new ConflictException(ErrorCode.AD_ALREADY_OPEN);
		}
	}

	private void savePosition(PlayerAd ad, AdPositionRequest request) {
		AdPosition position = new AdPosition();
		position.setAd(ad);
		position.setPosition(request.position());
		position.setLevel(request.level());
		position.setNeededCount(request.neededCount());
		position.setFeePerPerson(request.feePerPerson());
		adPositionRepository.save(position);
	}

	@Override
	@Transactional
	public AdDetailResponse close(CurrentUser currentUser, Long adId) {
		PlayerAd ad = playerAdRepository.lockOwn(adId, currentUser.userId())
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
		if (AdRule.status(ad, clock.instant()) != AdStatus.CLOSED) {
			adClosingService.close(ad, AdCloseReason.OWNER);
		}
		return detail(currentUser, adId);
	}

	@Override
	public AdCardResponse card(PlayerAd ad) {
		return toCard(ad, clock.instant(), null, adPositions.of(List.of(ad.getId())).get(ad.getId()));
	}

	@Override
	public Map<Long, BookingAdResponse> activeAds(Collection<Long> bookingIds) {
		List<PlayerAd> ads = playerAdRepository.findActive(bookingIds, AdRule.earliestMatch(clock.instant()));
		Map<Long, List<AdPositionResponse>> positions = adPositions.of(ads.stream().map(PlayerAd::getId).toList());
		Map<Long, BookingAdResponse> activeAds = new HashMap<>();
		for (PlayerAd ad : ads) {
			int openCount = 0;
			for (AdPositionResponse position : positions.get(ad.getId())) {
				openCount += position.openCount();
			}
			activeAds.put(ad.getBooking().getId(), new BookingAdResponse(ad.getId(), ad.getStatus(), openCount));
		}
		return activeAds;
	}

	private AdCardResponse toCard(PlayerAd ad, Instant now, Integer pendingRequestCount,
			List<AdPositionResponse> positions) {
		Booking booking = ad.getBooking();
		Pitch pitch = booking.getPitch();
		Business business = pitch.getBusiness();
		return new AdCardResponse(ad.getId(), AdRule.status(ad, now), business.getName(), pitch.getName(),
				business.getDistrict().getName(), booking.getStartsAt(), pendingRequestCount, positions);
	}

}
