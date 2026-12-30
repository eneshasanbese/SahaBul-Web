package com.sahabul.controller.interfaces;

import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.business.PendingCountResponse;
import com.sahabul.dto.complaint.ComplaintCardResponse;
import com.sahabul.dto.complaint.ComplaintDetailResponse;
import com.sahabul.dto.complaint.ComplaintStatus;
import com.sahabul.dto.complaint.ComplaintType;
import com.sahabul.dto.complaint.ContentRemovalResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

public interface IComplaintAdminController {

	@GetMapping("/api/admin/complaints")
	PageResponse<ComplaintCardResponse> list(@RequestParam ComplaintStatus status,
			@RequestParam(required = false) ComplaintType type, @Valid PageQuery query);

	@GetMapping("/api/admin/complaints/pending-count")
	PendingCountResponse countPending();

	@GetMapping("/api/admin/complaints/{id}")
	ComplaintDetailResponse detail(@PathVariable Long id);

	@PostMapping("/api/admin/complaints/{id}/reject")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void reject(@PathVariable Long id);

	@PostMapping("/api/admin/complaints/{id}/remove-content")
	ContentRemovalResponse removeContent(@PathVariable Long id);

}
