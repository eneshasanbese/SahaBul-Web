package com.sahabul.controller.impl;

import com.sahabul.controller.interfaces.IBusinessAdminController;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.business.BusinessDetailResponse;
import com.sahabul.dto.business.BusinessSummaryResponse;
import com.sahabul.dto.business.PendingCountResponse;
import com.sahabul.dto.business.RejectionRequest;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.service.interfaces.IBusinessAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class BusinessAdminControllerImpl implements IBusinessAdminController {

	private final IBusinessAdminService businessAdminService;

	@Override
	public PageResponse<BusinessSummaryResponse> list(BusinessStatus status, String search, PageQuery query) {
		return businessAdminService.list(status, search, query);
	}

	@Override
	public PendingCountResponse countPending() {
		return businessAdminService.countPending();
	}

	@Override
	public BusinessDetailResponse detail(Long id) {
		return businessAdminService.detail(id);
	}

	@Override
	public void approve(Long id) {
		businessAdminService.approve(id);
	}

	@Override
	public void reject(Long id, RejectionRequest request) {
		businessAdminService.reject(id, request.reason());
	}

}
