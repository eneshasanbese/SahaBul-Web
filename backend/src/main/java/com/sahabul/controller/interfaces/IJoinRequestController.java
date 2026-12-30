package com.sahabul.controller.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.ad.AdDetailResponse;
import com.sahabul.dto.ad.JoinRequestCardResponse;
import com.sahabul.dto.ad.JoinRequestCreateRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;

public interface IJoinRequestController {

	@PostMapping("/api/ads/{id}/requests")
	@ResponseStatus(HttpStatus.CREATED)
	AdDetailResponse send(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id,
			@Valid @RequestBody JoinRequestCreateRequest request);

	@GetMapping("/api/join-requests")
	PageResponse<JoinRequestCardResponse> listOwn(@AuthenticationPrincipal CurrentUser currentUser,
			@Valid PageQuery page);

	@PostMapping("/api/join-requests/{id}/withdraw")
	AdDetailResponse withdraw(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id);

	@PostMapping("/api/join-requests/{id}/leave")
	AdDetailResponse leave(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id);

	@PostMapping("/api/join-requests/{id}/accept")
	AdDetailResponse accept(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id);

	@PostMapping("/api/join-requests/{id}/reject")
	AdDetailResponse reject(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id);

	@PostMapping("/api/join-requests/{id}/remove")
	AdDetailResponse remove(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id);

}
