package com.sahabul.controller.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.pitch.PitchDetailResponse;
import com.sahabul.dto.pitch.PitchPrices;
import com.sahabul.dto.pitch.PitchRequest;
import com.sahabul.dto.pitch.PitchSummaryResponse;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.multipart.MultipartFile;

public interface IPitchController {

	@GetMapping("/api/business/pitches")
	List<PitchSummaryResponse> list(@AuthenticationPrincipal CurrentUser currentUser);

	@PostMapping("/api/business/pitches")
	@ResponseStatus(HttpStatus.CREATED)
	PitchDetailResponse add(@AuthenticationPrincipal CurrentUser currentUser,
			@Valid @RequestBody PitchRequest request);

	@GetMapping("/api/business/pitches/{id}")
	PitchDetailResponse detail(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id);

	@PutMapping("/api/business/pitches/{id}")
	PitchDetailResponse update(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id,
			@Valid @RequestBody PitchRequest request);

	@PutMapping("/api/business/pitches/{id}/prices")
	PitchDetailResponse updatePrices(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id,
			@Valid @RequestBody PitchPrices prices);

	@PostMapping("/api/business/pitches/{id}/publish")
	PitchDetailResponse publish(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id);

	@PostMapping("/api/business/pitches/{id}/unpublish")
	PitchDetailResponse unpublish(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id);

	// Fotoğraflar: cevap, sahanın fotoğraf kimliklerinin yeni sırasıdır

	@PostMapping("/api/business/pitches/{id}/photos")
	@ResponseStatus(HttpStatus.CREATED)
	List<Long> addPhoto(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id,
			@RequestParam MultipartFile file) throws IOException;

	@DeleteMapping("/api/business/pitches/{id}/photos/{photoId}")
	List<Long> removePhoto(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id,
			@PathVariable Long photoId);

	@PostMapping("/api/business/pitches/{id}/photos/{photoId}/cover")
	List<Long> makeCover(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id,
			@PathVariable Long photoId);

}
