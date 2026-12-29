package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.enums.UserRole;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.ForbiddenException;
import com.sahabul.exception.NotFoundException;
import com.sahabul.repository.EmployeeRepository;
import com.sahabul.repository.EmployeeRepository.CurrentJob;
import com.sahabul.repository.PitchRepository;
import com.sahabul.service.interfaces.IBusinessAccessService;
import com.sahabul.service.interfaces.IBusinessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BusinessAccessServiceImpl implements IBusinessAccessService {

	private final IBusinessService businessService;

	private final EmployeeRepository employeeRepository;

	private final PitchRepository pitchRepository;

	@Override
	@Transactional(readOnly = true)
	public Long businessId(CurrentUser currentUser) {
		if (currentUser.role() == UserRole.OWNER) {
			return businessService.approvedBusinessId(currentUser.userId());
		}
		CurrentJob job = employeeRepository.findCurrentJob(currentUser.userId())
				.orElseThrow(() -> new ForbiddenException(ErrorCode.ACCESS_DENIED));
		if (job.isOwnerSuspended()) {
			throw new ForbiddenException(ErrorCode.OWNER_SUSPENDED);
		}
		return job.getBusinessId();
	}

	@Override
	@Transactional(readOnly = true)
	public void requirePitch(CurrentUser currentUser, Long pitchId) {
		Long ownBusinessId = businessId(currentUser);
		Long pitchBusinessId = pitchRepository.findBusinessId(pitchId)
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
		if (!pitchBusinessId.equals(ownBusinessId)) {
			throw new ForbiddenException(ErrorCode.ACCESS_DENIED);
		}
	}

}
