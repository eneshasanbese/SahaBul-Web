package com.sahabul.controller.impl;

import com.sahabul.controller.interfaces.IComplaintAdminController;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.business.PendingCountResponse;
import com.sahabul.dto.complaint.ComplaintCardResponse;
import com.sahabul.dto.complaint.ComplaintDetailResponse;
import com.sahabul.dto.complaint.ComplaintStatus;
import com.sahabul.dto.complaint.ComplaintType;
import com.sahabul.dto.complaint.ContentRemovalResponse;
import com.sahabul.service.interfaces.IComplaintAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ComplaintAdminControllerImpl implements IComplaintAdminController {

	private final IComplaintAdminService complaintAdminService;

	@Override
	public PageResponse<ComplaintCardResponse> list(ComplaintStatus status, ComplaintType type, PageQuery query) {
		return complaintAdminService.list(status, type, query);
	}

	@Override
	public PendingCountResponse countPending() {
		return complaintAdminService.countPending();
	}

	@Override
	public ComplaintDetailResponse detail(Long id) {
		return complaintAdminService.detail(id);
	}

	@Override
	public void reject(Long id) {
		complaintAdminService.reject(id);
	}

	@Override
	public ContentRemovalResponse removeContent(Long id) {
		return complaintAdminService.removeContent(id);
	}

}
