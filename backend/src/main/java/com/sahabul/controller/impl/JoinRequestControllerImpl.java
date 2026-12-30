package com.sahabul.controller.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.controller.interfaces.IJoinRequestController;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.ad.AdDetailResponse;
import com.sahabul.dto.ad.JoinRequestCardResponse;
import com.sahabul.dto.ad.JoinRequestCreateRequest;
import com.sahabul.service.interfaces.IJoinRequestService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class JoinRequestControllerImpl implements IJoinRequestController {

	private final IJoinRequestService joinRequestService;

	@Override
	public AdDetailResponse send(CurrentUser currentUser, Long id, JoinRequestCreateRequest request) {
		return joinRequestService.send(currentUser, id, request);
	}

	@Override
	public PageResponse<JoinRequestCardResponse> listOwn(CurrentUser currentUser, PageQuery page) {
		return joinRequestService.listOwn(currentUser, page);
	}

	@Override
	public AdDetailResponse withdraw(CurrentUser currentUser, Long id) {
		return joinRequestService.withdraw(currentUser, id);
	}

	@Override
	public AdDetailResponse leave(CurrentUser currentUser, Long id) {
		return joinRequestService.leave(currentUser, id);
	}

	@Override
	public AdDetailResponse accept(CurrentUser currentUser, Long id) {
		return joinRequestService.accept(currentUser, id);
	}

	@Override
	public AdDetailResponse reject(CurrentUser currentUser, Long id) {
		return joinRequestService.reject(currentUser, id);
	}

	@Override
	public AdDetailResponse remove(CurrentUser currentUser, Long id) {
		return joinRequestService.remove(currentUser, id);
	}

}
