package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.discovery.DaySlotsResponse;
import com.sahabul.dto.discovery.PitchCardResponse;
import com.sahabul.dto.discovery.PitchPageResponse;
import com.sahabul.dto.discovery.PitchSearchQuery;
import com.sahabul.dto.discovery.SlotResponse;
import com.sahabul.dto.pitch.PitchPrices;
import com.sahabul.entity.Booking;
import com.sahabul.entity.Business;
import com.sahabul.entity.Pitch;
import com.sahabul.entity.SlotClosure;
import com.sahabul.enums.UserRole;
import com.sahabul.exception.BusinessRuleException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.repository.BookingRepository;
import com.sahabul.repository.FavoriteRepository;
import com.sahabul.repository.PitchPhotoRepository;
import com.sahabul.repository.PitchRepository;
import com.sahabul.repository.ReviewRepository;
import com.sahabul.repository.ReviewRepository.Rating;
import com.sahabul.repository.SlotClosureRepository;
import com.sahabul.service.interfaces.IDiscoveryService;
import com.sahabul.service.interfaces.IPitchHoursService;
import com.sahabul.service.interfaces.IPitchVisibilityService;
import com.sahabul.service.interfaces.IReviewService;
import com.sahabul.service.interfaces.ISlotService;
import com.sahabul.service.schedule.OpenSlot;
import com.sahabul.service.schedule.PitchHours;
import com.sahabul.service.schedule.SlotPrices;
import com.sahabul.util.TurkeyTime;
import com.sahabul.util.TurkishText;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DiscoveryServiceImpl implements IDiscoveryService {

	/** Saha sayfasında gösterilen yorum sayısı (Ekran 8). */
	private static final int LATEST_REVIEW_COUNT = 2;

	private final IPitchVisibilityService pitchVisibilityService;

	private final IPitchHoursService pitchHoursService;

	private final IReviewService reviewService;

	private final PitchCards pitchCards;

	private final PitchRepository pitchRepository;

	private final PitchPhotoRepository pitchPhotoRepository;

	private final ReviewRepository reviewRepository;

	private final FavoriteRepository favoriteRepository;

	private final BookingRepository bookingRepository;

	private final SlotClosureRepository slotClosureRepository;

	private final Clock clock;

	// Arama

	@Override
	public PageResponse<PitchCardResponse> search(PitchSearchQuery query, PageQuery page) {
		Pageable pageable = page.toPageable();
		if (query.date() != null) {
			return PageResponse.of(searchSlot(query, pageable));
		}
		Page<Long> pitchIds = pitchRepository.search(TurkishText.searchKey(query.search()), query.provinceId(),
				query.districtId(), query.minRating(), query.minPrice(), query.maxPrice(), null, clock.instant(),
				pageable);
		List<PitchCardResponse> cards = pitchCards.of(pitchCards.load(pitchIds.getContent()), Map.of());
		return PageResponse.of(new PageImpl<>(cards, pageable, pitchIds.getTotalElements()));
	}

	/**
	 * Sorgu, saati dolu veya kapatılmış sahaları ayıklar. Sahanın o saatte açık olduğu ve saatin fiyatı burada
	 * hesaplanır; bu yüzden sayfa da burada bölünür.
	 */
	private Page<PitchCardResponse> searchSlot(PitchSearchQuery query, Pageable pageable) {
		Instant startsAt = TurkeyTime.at(query.date(), query.hour());
		Instant now = clock.instant();
		if (!startsAt.isAfter(now) || query.date().isAfter(lastBookableDate())) {
			return Page.empty(pageable);
		}
		List<Long> pitchIds = pitchRepository.search(TurkishText.searchKey(query.search()), query.provinceId(),
				query.districtId(), query.minRating(), null, null, startsAt, now, Pageable.unpaged()).getContent();
		Map<Long, PitchHours> hours = pitchHoursService.load(pitchIds);

		List<Pitch> found = new ArrayList<>();
		Map<Long, BigDecimal> slotPrices = new HashMap<>();
		for (Pitch pitch : pitchCards.load(pitchIds)) {
			Optional<BigDecimal> price = hours.get(pitch.getId()).slotAt(startsAt)
					.flatMap(slot -> SlotPrices.of(pitch, slot))
					.filter(query::includesPrice);
			if (price.isPresent()) {
				found.add(pitch);
				slotPrices.put(pitch.getId(), price.get());
			}
		}
		int start = (int) Math.min(pageable.getOffset(), found.size());
		int end = Math.min(start + pageable.getPageSize(), found.size());
		return new PageImpl<>(pitchCards.of(found.subList(start, end), slotPrices), pageable, found.size());
	}

	// Saha sayfası

	@Override
	public PitchPageResponse page(CurrentUser currentUser, Long pitchId) {
		Pitch pitch = pitchVisibilityService.requireVisible(pitchId);
		Business business = pitch.getBusiness();
		PitchPrices prices = new PitchPrices(pitch.getWeekdayDayPrice(), pitch.getWeekdayEveningPrice(),
				pitch.getWeekendDayPrice(), pitch.getWeekendEveningPrice(), pitch.getEveningStartHour());
		Rating rating = reviewRepository.ratings(List.of(pitchId)).stream().findFirst().orElse(null);
		boolean favorite = currentUser != null && currentUser.role() == UserRole.PLAYER
				&& favoriteRepository.existsByUserIdAndPitchId(currentUser.userId(), pitchId);
		return new PitchPageResponse(pitchId, business.getName(), pitch.getName(), pitch.getDescription(),
				pitch.isCovered(), pitch.getPlayersPerSide(), pitch.isHasShower(), pitch.isHasParking(),
				business.getAddress(), business.getDistrict().getName(),
				business.getDistrict().getProvince().getName(), prices, pitchPhotoRepository.findIds(pitchId),
				rating == null ? null : rating.getAverageRating(), rating == null ? 0 : rating.getReviewCount(),
				favorite, reviewService.latest(currentUser, pitch, LATEST_REVIEW_COUNT));
	}

	@Override
	public DaySlotsResponse slots(Long pitchId, LocalDate wantedDate) {
		Pitch pitch = pitchVisibilityService.requireVisible(pitchId);
		Instant now = clock.instant();
		LocalDate today = TurkeyTime.dateOf(now);
		LocalDate date = wantedDate == null ? today : wantedDate;
		if (date.isBefore(today) || date.isAfter(lastBookableDate())) {
			throw new BusinessRuleException(ErrorCode.DATE_OUT_OF_RANGE);
		}

		List<OpenSlot> openSlots = pitchHoursService.load(List.of(pitchId)).get(pitchId).slots(date);
		Set<Instant> takenTimes = takenTimes(pitchId, date, now);
		List<SlotResponse> slots = new ArrayList<>();
		for (OpenSlot slot : openSlots) {
			if (slot.startsAt().isAfter(now)) {
				slots.add(new SlotResponse(slot.startsAt(), SlotPrices.of(pitch, slot).orElseThrow(),
						!takenTimes.contains(slot.startsAt())));
			}
		}
		return new DaySlotsResponse(date, today, openSlots.isEmpty(), slots);
	}

	// Yardımcılar

	/** Rezervasyonu, süresi dolmamış ayırması veya kapatması olan saatler. */
	private Set<Instant> takenTimes(Long pitchId, LocalDate date, Instant now) {
		Instant dayStart = TurkeyTime.at(date, 0);
		Instant dayEnd = TurkeyTime.at(date.plusDays(1), 0);
		Set<Instant> times = new HashSet<>();
		for (Booking booking : bookingRepository.findActiveBetween(pitchId, dayStart, dayEnd, now)) {
			times.add(booking.getStartsAt());
		}
		for (SlotClosure closure : slotClosureRepository.findBetween(pitchId, dayStart, dayEnd)) {
			times.add(closure.getStartsAt());
		}
		return times;
	}

	private LocalDate lastBookableDate() {
		return TurkeyTime.dateOf(clock.instant()).plusDays(ISlotService.DAYS_AHEAD);
	}

}
