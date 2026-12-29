package com.sahabul.controller.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.discovery.DaySlotsResponse;
import com.sahabul.dto.discovery.PitchCardResponse;
import com.sahabul.dto.discovery.PitchPageResponse;
import com.sahabul.dto.discovery.PitchReviewsResponse;
import com.sahabul.dto.discovery.PitchSearchQuery;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/** Girişsiz kişiye de açık adresler; girişsiz istekte {@code currentUser} null'dır. */
public interface IDiscoveryController {

	@GetMapping("/api/pitches")
	PageResponse<PitchCardResponse> search(@Valid PitchSearchQuery query, @Valid PageQuery page);

	@GetMapping("/api/pitches/{id}")
	PitchPageResponse page(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id);

	@GetMapping("/api/pitches/{id}/slots")
	DaySlotsResponse slots(@PathVariable Long id, @RequestParam(required = false) LocalDate date);

	@GetMapping("/api/pitches/{id}/reviews")
	PitchReviewsResponse reviews(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id,
			@Valid PageQuery page);

}
