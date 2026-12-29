package com.sahabul.controller.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.controller.interfaces.IPitchHoursController;
import com.sahabul.dto.hours.WorkingHoursRequest;
import com.sahabul.dto.hours.WorkingHoursResponse;
import com.sahabul.service.interfaces.IPitchHoursService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PitchHoursControllerImpl implements IPitchHoursController {

	private final IPitchHoursService pitchHoursService;

	@Override
	public WorkingHoursResponse get(CurrentUser currentUser, Long id) {
		return pitchHoursService.get(currentUser, id);
	}

	@Override
	public WorkingHoursResponse save(CurrentUser currentUser, Long id, WorkingHoursRequest request) {
		return pitchHoursService.save(currentUser, id, request);
	}

}
