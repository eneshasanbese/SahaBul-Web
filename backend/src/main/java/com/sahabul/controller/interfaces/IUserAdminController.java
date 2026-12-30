package com.sahabul.controller.interfaces;

import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.user.UserSummaryResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

public interface IUserAdminController {

	@GetMapping("/api/admin/users")
	PageResponse<UserSummaryResponse> list(@RequestParam(required = false) String search, @Valid PageQuery query);

	@PostMapping("/api/admin/users/{id}/suspend")
	UserSummaryResponse suspend(@PathVariable Long id);

	@PostMapping("/api/admin/users/{id}/reactivate")
	UserSummaryResponse reactivate(@PathVariable Long id);

}
