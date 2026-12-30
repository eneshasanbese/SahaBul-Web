package com.sahabul.controller.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.complaint.ComplaintRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;

public interface IComplaintController {

	@PostMapping("/api/reviews/{id}/complaints")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void complainAboutReview(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id,
			@Valid @RequestBody ComplaintRequest request);

	@PostMapping("/api/replies/{id}/complaints")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void complainAboutReply(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id,
			@Valid @RequestBody ComplaintRequest request);

	@PostMapping("/api/ads/{id}/complaints")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void complainAboutAd(@AuthenticationPrincipal CurrentUser currentUser, @PathVariable Long id,
			@Valid @RequestBody ComplaintRequest request);

}
