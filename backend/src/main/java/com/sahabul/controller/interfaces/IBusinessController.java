package com.sahabul.controller.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.business.ApplicationRequest;
import com.sahabul.dto.business.BusinessRequest;
import com.sahabul.dto.business.BusinessResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;

public interface IBusinessController {

	/** Sahip hiç başvurmadıysa gövdesiz 204 döner. */
	@GetMapping("/api/business")
	ResponseEntity<BusinessResponse> get(@AuthenticationPrincipal CurrentUser currentUser);

	/** İlk başvuru ve reddedilen başvurunun yeniden gönderilmesi. */
	@PutMapping("/api/business/application")
	BusinessResponse apply(@AuthenticationPrincipal CurrentUser currentUser,
			@Valid @RequestBody ApplicationRequest request);

	@PutMapping("/api/business")
	BusinessResponse update(@AuthenticationPrincipal CurrentUser currentUser,
			@Valid @RequestBody BusinessRequest request);

}
