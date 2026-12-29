package com.sahabul.controller.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.discovery.PitchCardResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.ResponseStatus;

public interface IFavoriteController {

	@GetMapping("/api/favorites")
	PageResponse<PitchCardResponse> list(@AuthenticationPrincipal CurrentUser currentUser, @Valid PageQuery page);

	@PutMapping("/api/favorites/{pitchId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void add(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long pitchId);

	@DeleteMapping("/api/favorites/{pitchId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void remove(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long pitchId);

}
