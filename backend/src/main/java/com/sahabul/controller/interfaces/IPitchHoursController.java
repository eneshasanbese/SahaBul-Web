package com.sahabul.controller.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.hours.WorkingHoursRequest;
import com.sahabul.dto.hours.WorkingHoursResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;

public interface IPitchHoursController {

	@GetMapping("/api/business/pitches/{id}/working-hours")
	WorkingHoursResponse get(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id);

	@PutMapping("/api/business/pitches/{id}/working-hours")
	WorkingHoursResponse save(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id,
			@Valid @RequestBody WorkingHoursRequest request);

}
