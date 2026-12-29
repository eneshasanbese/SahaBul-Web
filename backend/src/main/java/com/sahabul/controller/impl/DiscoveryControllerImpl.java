package com.sahabul.controller.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.controller.interfaces.IDiscoveryController;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.discovery.DaySlotsResponse;
import com.sahabul.dto.discovery.PitchCardResponse;
import com.sahabul.dto.discovery.PitchPageResponse;
import com.sahabul.dto.discovery.PitchReviewsResponse;
import com.sahabul.dto.discovery.PitchSearchQuery;
import com.sahabul.service.interfaces.IDiscoveryService;
import com.sahabul.service.interfaces.IReviewService;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class DiscoveryControllerImpl implements IDiscoveryController {

	private final IDiscoveryService discoveryService;

	private final IReviewService reviewService;

	@Override
	public PageResponse<PitchCardResponse> search(PitchSearchQuery query, PageQuery page) {
		return discoveryService.search(query, page);
	}

	@Override
	public PitchPageResponse page(CurrentUser currentUser, Long id) {
		return discoveryService.page(currentUser, id);
	}

	@Override
	public DaySlotsResponse slots(Long id, LocalDate date) {
		return discoveryService.slots(id, date);
	}

	@Override
	public PitchReviewsResponse reviews(CurrentUser currentUser, Long id, PageQuery page) {
		return reviewService.list(currentUser, id, page);
	}

}
