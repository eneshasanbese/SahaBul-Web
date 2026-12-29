package com.sahabul.controller.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.controller.interfaces.IPitchController;
import com.sahabul.dto.pitch.PitchDetailResponse;
import com.sahabul.dto.pitch.PitchPrices;
import com.sahabul.dto.pitch.PitchRequest;
import com.sahabul.dto.pitch.PitchSummaryResponse;
import com.sahabul.service.interfaces.IPitchPhotoService;
import com.sahabul.service.interfaces.IPitchService;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
public class PitchControllerImpl implements IPitchController {

	private final IPitchService pitchService;

	private final IPitchPhotoService pitchPhotoService;

	@Override
	public List<PitchSummaryResponse> list(CurrentUser currentUser) {
		return pitchService.list(currentUser);
	}

	@Override
	public PitchDetailResponse add(CurrentUser currentUser, PitchRequest request) {
		return pitchService.add(currentUser, request);
	}

	@Override
	public PitchDetailResponse detail(CurrentUser currentUser, Long id) {
		return pitchService.detail(currentUser, id);
	}

	@Override
	public PitchDetailResponse update(CurrentUser currentUser, Long id, PitchRequest request) {
		return pitchService.update(currentUser, id, request);
	}

	@Override
	public PitchDetailResponse updatePrices(CurrentUser currentUser, Long id, PitchPrices prices) {
		return pitchService.updatePrices(currentUser, id, prices);
	}

	@Override
	public PitchDetailResponse publish(CurrentUser currentUser, Long id) {
		return pitchService.publish(currentUser, id);
	}

	@Override
	public PitchDetailResponse unpublish(CurrentUser currentUser, Long id) {
		return pitchService.unpublish(currentUser, id);
	}

	@Override
	public List<Long> addPhoto(CurrentUser currentUser, Long id, MultipartFile file) throws IOException {
		return pitchPhotoService.add(currentUser, id, file.getBytes());
	}

	@Override
	public List<Long> removePhoto(CurrentUser currentUser, Long id, Long photoId) {
		return pitchPhotoService.remove(currentUser, id, photoId);
	}

	@Override
	public List<Long> makeCover(CurrentUser currentUser, Long id, Long photoId) {
		return pitchPhotoService.makeCover(currentUser, id, photoId);
	}

}
