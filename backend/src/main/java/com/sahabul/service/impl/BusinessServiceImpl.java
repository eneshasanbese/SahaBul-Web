package com.sahabul.service.impl;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.business.ApplicationRequest;
import com.sahabul.dto.business.BusinessRequest;
import com.sahabul.dto.business.BusinessResponse;
import com.sahabul.entity.Business;
import com.sahabul.entity.District;
import com.sahabul.entity.Province;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.exception.ConflictException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.ForbiddenException;
import com.sahabul.exception.NotFoundException;
import com.sahabul.repository.BusinessRepository;
import com.sahabul.repository.DistrictRepository;
import com.sahabul.repository.UserRepository;
import com.sahabul.service.interfaces.IBusinessService;
import java.time.Clock;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BusinessServiceImpl implements IBusinessService {

	private final BusinessRepository businessRepository;

	private final DistrictRepository districtRepository;

	private final UserRepository userRepository;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public Optional<BusinessResponse> find(CurrentUser currentUser) {
		return businessRepository.findByOwner(currentUser.userId()).map(this::toResponse);
	}

	@Override
	@Transactional
	public BusinessResponse apply(CurrentUser currentUser, ApplicationRequest request) {
		Business business = businessRepository.lockByOwner(currentUser.userId()).orElse(null);
		if (business == null) {
			business = new Business();
			business.setOwner(userRepository.getReferenceById(currentUser.userId()));
		} else if (business.getStatus() != BusinessStatus.REJECTED) {
			throw new ConflictException(ErrorCode.APPLICATION_NOT_EDITABLE);
		}

		business.setName(request.name());
		business.setPhone(request.phone());
		business.setDistrict(findDistrict(request.districtId()));
		business.setAddress(request.address());
		business.setTaxNumber(request.taxNumber());
		business.setStatus(BusinessStatus.PENDING);
		business.setSubmittedAt(clock.instant());
		business.setDecidedAt(null);
		business.setRejectionReason(null);
		// Hemen yazılır: aynı sahibin veya aynı vergi numarasının ikinci kaydını benzersiz indeks burada durdurur
		return toResponse(businessRepository.saveAndFlush(business));
	}

	@Override
	@Transactional
	public BusinessResponse update(CurrentUser currentUser, BusinessRequest request) {
		Business business = findApproved(currentUser.userId());
		business.setName(request.name());
		business.setPhone(request.phone());
		business.setDistrict(findDistrict(request.districtId()));
		business.setAddress(request.address());
		return toResponse(business);
	}

	/** {@code IBusinessAccessService.canManage} bu hatayı yakalar; hata çağıranın transaction'ını geri aldırmaz. */
	@Override
	@Transactional(readOnly = true, noRollbackFor = ForbiddenException.class)
	public Long approvedBusinessId(Long ownerId) {
		return findApproved(ownerId).getId();
	}

	private Business findApproved(Long ownerId) {
		return businessRepository.findByOwner(ownerId)
				.filter(business -> business.getStatus() == BusinessStatus.APPROVED)
				.orElseThrow(() -> new ForbiddenException(ErrorCode.BUSINESS_NOT_APPROVED));
	}

	private District findDistrict(Long districtId) {
		return districtRepository.findById(districtId)
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND).withField("districtId", "İlçe seç."));
	}

	private BusinessResponse toResponse(Business business) {
		District district = business.getDistrict();
		Province province = district.getProvince();
		return new BusinessResponse(business.getStatus(), business.getName(), business.getPhone(), province.getId(),
				province.getName(), district.getId(), district.getName(), business.getAddress(),
				business.getTaxNumber(), business.getRejectionReason());
	}

}
