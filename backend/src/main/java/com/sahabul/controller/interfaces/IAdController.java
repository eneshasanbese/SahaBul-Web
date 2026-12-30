package com.sahabul.controller.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.ad.AdCardResponse;
import com.sahabul.dto.ad.AdDetailResponse;
import com.sahabul.dto.ad.AdRequest;
import com.sahabul.dto.ad.AdSearchQuery;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;

public interface IAdController {

	@GetMapping("/api/ads")
	PageResponse<AdCardResponse> search(@AuthenticationPrincipal CurrentUser currentUser, @Valid AdSearchQuery query,
			@Valid PageQuery page);

	@GetMapping("/api/ads/mine")
	PageResponse<AdCardResponse> listOwn(@AuthenticationPrincipal CurrentUser currentUser, @Valid PageQuery page);

	@GetMapping("/api/ads/{id}")
	AdDetailResponse detail(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id);

	@PostMapping("/api/ads")
	@ResponseStatus(HttpStatus.CREATED)
	AdDetailResponse open(@AuthenticationPrincipal CurrentUser currentUser, @Valid @RequestBody AdRequest request);

	@PostMapping("/api/ads/{id}/close")
	AdDetailResponse close(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id);

}
