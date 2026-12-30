package com.sahabul.controller.impl;

import com.sahabul.controller.interfaces.IUserAdminController;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.user.UserSummaryResponse;
import com.sahabul.service.interfaces.IUserAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class UserAdminControllerImpl implements IUserAdminController {

	private final IUserAdminService userAdminService;

	@Override
	public PageResponse<UserSummaryResponse> list(String search, PageQuery query) {
		return userAdminService.list(search, query);
	}

	@Override
	public UserSummaryResponse suspend(Long id) {
		return userAdminService.suspend(id);
	}

	@Override
	public UserSummaryResponse reactivate(Long id) {
		return userAdminService.reactivate(id);
	}

}
