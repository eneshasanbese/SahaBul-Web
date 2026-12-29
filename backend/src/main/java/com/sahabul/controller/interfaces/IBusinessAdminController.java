package com.sahabul.controller.interfaces;

import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.business.BusinessDetailResponse;
import com.sahabul.dto.business.BusinessSummaryResponse;
import com.sahabul.dto.business.PendingCountResponse;
import com.sahabul.dto.business.RejectionRequest;
import com.sahabul.enums.BusinessStatus;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

public interface IBusinessAdminController {

	@GetMapping("/api/admin/businesses")
	PageResponse<BusinessSummaryResponse> list(@RequestParam BusinessStatus status,
			@RequestParam(required = false) String search, @Valid PageQuery query);

	@GetMapping("/api/admin/businesses/pending-count")
	PendingCountResponse countPending();

	@GetMapping("/api/admin/businesses/{id}")
	BusinessDetailResponse detail(@PathVariable Long id);

	@PostMapping("/api/admin/businesses/{id}/approve")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void approve(@PathVariable Long id);

	@PostMapping("/api/admin/businesses/{id}/reject")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void reject(@PathVariable Long id, @Valid @RequestBody RejectionRequest request);

}
