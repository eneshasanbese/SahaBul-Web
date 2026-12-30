package com.sahabul.controller.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.controller.interfaces.IAdController;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.ad.AdCardResponse;
import com.sahabul.dto.ad.AdDetailResponse;
import com.sahabul.dto.ad.AdRequest;
import com.sahabul.dto.ad.AdSearchQuery;
import com.sahabul.service.interfaces.IAdService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AdControllerImpl implements IAdController {

	private final IAdService adService;

	@Override
	public PageResponse<AdCardResponse> search(CurrentUser currentUser, AdSearchQuery query, PageQuery page) {
		return adService.search(currentUser, query, page);
	}

	@Override
	public PageResponse<AdCardResponse> listOwn(CurrentUser currentUser, PageQuery page) {
		return adService.listOwn(currentUser, page);
	}

	@Override
	public AdDetailResponse detail(CurrentUser currentUser, Long id) {
		return adService.detail(currentUser, id);
	}

	@Override
	public AdDetailResponse open(CurrentUser currentUser, AdRequest request) {
		return adService.open(currentUser, request);
	}

	@Override
	public AdDetailResponse close(CurrentUser currentUser, Long id) {
		return adService.close(currentUser, id);
	}

}
