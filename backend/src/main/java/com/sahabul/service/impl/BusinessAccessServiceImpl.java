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
		CurrentJob job = findJob(currentUser);
		if (job.isOwnerSuspended()) {
			throw new ForbiddenException(ErrorCode.OWNER_SUSPENDED);
		}
		return job.getBusinessId();
	}

	@Override
	@Transactional(readOnly = true)
	public void requirePitch(CurrentUser currentUser, Long pitchId) {
		requireSameBusiness(businessId(currentUser), pitchId);
	}

	/** {@link #requirePitch} bu sınıftan çağrılır; başka bean'den geçen hata, yakalansa da transaction'ı bozardı. */
	@Override
	@Transactional(readOnly = true)
	public boolean canManage(CurrentUser currentUser, Long pitchId) {
		if (currentUser.role() != UserRole.OWNER && currentUser.role() != UserRole.EMPLOYEE) {
			return false;
		}
		try {
			requirePitch(currentUser, pitchId);
			return true;
		} catch (ForbiddenException exception) {
			return false;
		}
	}

	@Override
	@Transactional(readOnly = true)
	public Long calendarBusinessId(CurrentUser currentUser) {
		if (currentUser.role() == UserRole.OWNER) {
			return businessService.approvedBusinessId(currentUser.userId());
		}
		return findJob(currentUser).getBusinessId();
	}

	@Override
	@Transactional(readOnly = true)
	public void requireCalendar(CurrentUser currentUser, Long pitchId) {
		if (currentUser.role() == UserRole.ADMIN) {
			findBusinessIdOfPitch(pitchId);
			return;
		}
		requireSameBusiness(calendarBusinessId(currentUser), pitchId);
	}

	private void requireSameBusiness(Long ownBusinessId, Long pitchId) {
		if (!findBusinessIdOfPitch(pitchId).equals(ownBusinessId)) {
			throw new ForbiddenException(ErrorCode.ACCESS_DENIED);
		}
	}

	private Long findBusinessIdOfPitch(Long pitchId) {
		return pitchRepository.findBusinessId(pitchId)
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
	}

	private CurrentJob findJob(CurrentUser currentUser) {
		return employeeRepository.findCurrentJob(currentUser.userId())
				.orElseThrow(() -> new ForbiddenException(ErrorCode.ACCESS_DENIED));
	}

}
