package com.sahabul.controller.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.controller.interfaces.IFavoriteController;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.discovery.PitchCardResponse;
import com.sahabul.service.interfaces.IFavoriteService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class FavoriteControllerImpl implements IFavoriteController {

	private final IFavoriteService favoriteService;

	@Override
	public PageResponse<PitchCardResponse> list(CurrentUser currentUser, PageQuery page) {
		return favoriteService.list(currentUser, page);
	}

	@Override
	public void add(CurrentUser currentUser, Long pitchId) {
		favoriteService.add(currentUser, pitchId);
	}

	@Override
	public void remove(CurrentUser currentUser, Long pitchId) {
		favoriteService.remove(currentUser, pitchId);
	}

}
