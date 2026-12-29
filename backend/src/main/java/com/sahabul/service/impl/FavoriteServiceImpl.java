package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.discovery.PitchCardResponse;
import com.sahabul.repository.FavoriteRepository;
import com.sahabul.service.interfaces.IFavoriteService;
import com.sahabul.service.interfaces.IPitchVisibilityService;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FavoriteServiceImpl implements IFavoriteService {

	private final IPitchVisibilityService pitchVisibilityService;

	private final PitchCards pitchCards;

	private final FavoriteRepository favoriteRepository;

	@Override
	@Transactional(readOnly = true)
	public PageResponse<PitchCardResponse> list(CurrentUser currentUser, PageQuery page) {
		Page<Long> pitchIds = favoriteRepository.findPitchIds(currentUser.userId(), page.toPageable());
		List<PitchCardResponse> cards = pitchCards.of(pitchCards.load(pitchIds.getContent()), Map.of());
		return PageResponse.of(new PageImpl<>(cards, page.toPageable(), pitchIds.getTotalElements()));
	}

	@Override
	@Transactional
	public void add(CurrentUser currentUser, Long pitchId) {
		pitchVisibilityService.requireVisible(pitchId);
		favoriteRepository.add(currentUser.userId(), pitchId);
	}

	@Override
	@Transactional
	public void remove(CurrentUser currentUser, Long pitchId) {
		favoriteRepository.remove(currentUser.userId(), pitchId);
	}

}
