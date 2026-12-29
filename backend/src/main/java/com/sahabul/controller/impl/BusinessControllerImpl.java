package com.sahabul.controller.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.controller.interfaces.IBusinessController;
import com.sahabul.dto.business.ApplicationRequest;
import com.sahabul.dto.business.BusinessRequest;
import com.sahabul.dto.business.BusinessResponse;
import com.sahabul.service.interfaces.IBusinessService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class BusinessControllerImpl implements IBusinessController {

	private final IBusinessService businessService;

	@Override
	public ResponseEntity<BusinessResponse> get(CurrentUser currentUser) {
		return businessService.find(currentUser)
				.map(ResponseEntity::ok)
				.orElseGet(() -> ResponseEntity.noContent().build());
	}

	@Override
	public BusinessResponse apply(CurrentUser currentUser, ApplicationRequest request) {
		return businessService.apply(currentUser, request);
	}

	@Override
	public BusinessResponse update(CurrentUser currentUser, BusinessRequest request) {
		return businessService.update(currentUser, request);
	}

}
