package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.pitch.BookingConflictResponse;
import com.sahabul.dto.pitch.PitchDetailResponse;
import com.sahabul.dto.pitch.PitchPrices;
import com.sahabul.dto.pitch.PitchRequest;
import com.sahabul.dto.pitch.PitchStatus;
import com.sahabul.dto.pitch.PitchStatusResponse;
import com.sahabul.dto.pitch.PitchSummaryResponse;
import com.sahabul.entity.Pitch;
import com.sahabul.exception.ConflictException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.repository.BusinessRepository;
import com.sahabul.repository.PitchPhotoRepository;
import com.sahabul.repository.PitchPhotoRepository.Cover;
import com.sahabul.repository.PitchRepository;
import com.sahabul.repository.PitchWorkingHourRepository;
import com.sahabul.repository.ReviewRepository;
import com.sahabul.repository.ReviewRepository.Rating;
import com.sahabul.service.interfaces.IBusinessAccessService;
import com.sahabul.service.interfaces.IPitchScheduleService;
import com.sahabul.service.interfaces.IPitchService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PitchServiceImpl implements IPitchService {

	private final IBusinessAccessService businessAccessService;

	private final IPitchScheduleService pitchScheduleService;

	private final BusinessRepository businessRepository;

	private final PitchRepository pitchRepository;

	private final PitchPhotoRepository pitchPhotoRepository;

	private final PitchWorkingHourRepository pitchWorkingHourRepository;

	private final ReviewRepository reviewRepository;

	// Okuma

	/** Saat, kapak ve puan bütün sahalar için birer sorguyla okunur; sorgu sayısı saha sayısına bağlı değildir. */
	@Override
	@Transactional(readOnly = true)
	public List<PitchSummaryResponse> list(CurrentUser currentUser) {
		Long businessId = businessAccessService.businessId(currentUser);
		List<Pitch> pitches = pitchRepository.findByBusinessIdOrderById(businessId);
		List<Long> pitchIds = idsOf(pitches);
		Set<Long> pitchesWithHours = pitchWorkingHourRepository.findPitchIdsWithHours(pitchIds);
		Map<Long, Long> covers = new HashMap<>();
		for (Cover cover : pitchPhotoRepository.findCovers(pitchIds)) {
			covers.put(cover.getPitchId(), cover.getPhotoId());
		}
		Map<Long, Rating> ratings = new HashMap<>();
		for (Rating rating : reviewRepository.ratings(pitchIds)) {
			ratings.put(rating.getPitchId(), rating);
		}

		return pitches.stream().map(pitch -> {
			Rating rating = ratings.get(pitch.getId());
			return new PitchSummaryResponse(pitch.getId(), pitch.getName(), pitch.isCovered(),
					pitch.getPlayersPerSide(), statusOf(pitch, pitchesWithHours), covers.get(pitch.getId()),
					rating == null ? null : rating.getAverageRating(), rating == null ? 0 : rating.getReviewCount());
		}).toList();
	}

	@Override
	@Transactional(readOnly = true)
	public PitchDetailResponse detail(CurrentUser currentUser, Long pitchId) {
		businessAccessService.requirePitch(currentUser, pitchId);
		return toDetail(pitchRepository.findById(pitchId).orElseThrow());
	}

	@Override
	@Transactional(readOnly = true)
	public List<PitchStatusResponse> listStatuses(Long businessId) {
		List<Pitch> pitches = pitchRepository.findByBusinessIdOrderById(businessId);
		Set<Long> pitchesWithHours = pitchWorkingHourRepository.findPitchIdsWithHours(idsOf(pitches));
		return pitches.stream()
				.map(pitch -> new PitchStatusResponse(pitch.getId(), pitch.getName(),
						statusOf(pitch, pitchesWithHours)))
				.toList();
	}

	// Değiştirme

	@Override
	@Transactional
	public PitchDetailResponse add(CurrentUser currentUser, PitchRequest request) {
		Pitch pitch = new Pitch();
		pitch.setBusiness(businessRepository.getReferenceById(businessAccessService.businessId(currentUser)));
		copyInfo(request, pitch);
		return toDetail(pitchRepository.save(pitch));
	}

	@Override
	@Transactional
	public PitchDetailResponse update(CurrentUser currentUser, Long pitchId, PitchRequest request) {
		Pitch pitch = lockOwnPitch(currentUser, pitchId);
		copyInfo(request, pitch);
		return toDetail(pitch);
	}

	@Override
	@Transactional
	public PitchDetailResponse updatePrices(CurrentUser currentUser, Long pitchId, PitchPrices prices) {
		Pitch pitch = lockOwnPitch(currentUser, pitchId);
		pitch.setWeekdayDayPrice(prices.weekdayDay());
		pitch.setWeekdayEveningPrice(prices.weekdayEvening());
		pitch.setWeekendDayPrice(prices.weekendDay());
		pitch.setWeekendEveningPrice(prices.weekendEvening());
		pitch.setEveningStartHour(prices.eveningStartHour());
		return toDetail(pitch);
	}

	@Override
	@Transactional
	public PitchDetailResponse publish(CurrentUser currentUser, Long pitchId) {
		Pitch pitch = lockOwnPitch(currentUser, pitchId);
		pitch.setPublished(true);
		return toDetail(pitch);
	}

	@Override
	@Transactional
	public PitchDetailResponse unpublish(CurrentUser currentUser, Long pitchId) {
		businessAccessService.requirePitch(currentUser, pitchId);
		pitchScheduleService.lock(pitchId);
		List<BookingConflictResponse> conflicts = pitchScheduleService.upcoming(pitchId);
		if (!conflicts.isEmpty()) {
			throw new ConflictException(ErrorCode.PITCH_HAS_BOOKINGS).with("conflicts", conflicts);
		}
		Pitch pitch = pitchRepository.findById(pitchId).orElseThrow();
		pitch.setPublished(false);
		return toDetail(pitch);
	}

	// Yardımcılar

	/** Kilit, aynı anda gelen başka bir kaydın eski bilgilerle ezilmesini önler. */
	private Pitch lockOwnPitch(CurrentUser currentUser, Long pitchId) {
		businessAccessService.requirePitch(currentUser, pitchId);
		return pitchRepository.lockById(pitchId).orElseThrow();
	}

	private void copyInfo(PitchRequest request, Pitch pitch) {
		pitch.setName(request.name());
		pitch.setDescription(request.description());
		pitch.setCovered(request.covered());
		pitch.setPlayersPerSide(request.playersPerSide());
		pitch.setHasShower(request.hasShower());
		pitch.setHasParking(request.hasParking());
	}

	private List<Long> idsOf(List<Pitch> pitches) {
		return pitches.stream().map(Pitch::getId).toList();
	}

	private PitchStatus statusOf(Pitch pitch, Set<Long> pitchesWithHours) {
		return PitchStatus.of(pitch.isPublished(), !pitchesWithHours.contains(pitch.getId()), isPricesMissing(pitch));
	}

	private boolean isPricesMissing(Pitch pitch) {
		return pitch.getWeekdayDayPrice() == null || pitch.getWeekdayEveningPrice() == null
				|| pitch.getWeekendDayPrice() == null || pitch.getWeekendEveningPrice() == null
				|| pitch.getEveningStartHour() == null;
	}

	private PitchDetailResponse toDetail(Pitch pitch) {
		List<Long> onlyThis = List.of(pitch.getId());
		Set<Long> pitchesWithHours = pitchWorkingHourRepository.findPitchIdsWithHours(onlyThis);
		Rating rating = reviewRepository.ratings(onlyThis).stream().findFirst().orElse(null);
		boolean pricesMissing = isPricesMissing(pitch);
		PitchPrices prices = pricesMissing ? null : new PitchPrices(pitch.getWeekdayDayPrice(),
				pitch.getWeekdayEveningPrice(), pitch.getWeekendDayPrice(), pitch.getWeekendEveningPrice(),
				pitch.getEveningStartHour());
		return new PitchDetailResponse(pitch.getId(), pitch.getName(), pitch.getDescription(), pitch.isCovered(),
				pitch.getPlayersPerSide(), pitch.isHasShower(), pitch.isHasParking(), statusOf(pitch, pitchesWithHours),
				pitchesWithHours.isEmpty(), pricesMissing, prices, pitchPhotoRepository.findIds(pitch.getId()),
				rating == null ? null : rating.getAverageRating(), rating == null ? 0 : rating.getReviewCount());
	}

}
