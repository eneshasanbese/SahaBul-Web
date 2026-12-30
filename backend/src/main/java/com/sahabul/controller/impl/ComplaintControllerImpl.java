package com.sahabul.controller.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.controller.interfaces.IComplaintController;
import com.sahabul.dto.complaint.ComplaintRequest;
import com.sahabul.service.interfaces.IComplaintService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ComplaintControllerImpl implements IComplaintController {

	private final IComplaintService complaintService;

	@Override
	public void complainAboutReview(CurrentUser currentUser, Long id, ComplaintRequest request) {
		complaintService.complainAboutReview(currentUser, id, request);
	}

	@Override
	public void complainAboutReply(CurrentUser currentUser, Long id, ComplaintRequest request) {
		complaintService.complainAboutReply(currentUser, id, request);
	}

	@Override
	public void complainAboutAd(CurrentUser currentUser, Long id, ComplaintRequest request) {
		complaintService.complainAboutAd(currentUser, id, request);
	}

}
