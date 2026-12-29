package com.sahabul.service.impl;

import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.business.BusinessDetailResponse;
import com.sahabul.dto.business.BusinessSummaryResponse;
import com.sahabul.dto.business.PendingCountResponse;
import com.sahabul.entity.Business;
import com.sahabul.entity.District;
import com.sahabul.entity.User;
import com.sahabul.enums.BusinessStatus;
import com.sahabul.exception.ConflictException;
import com.sahabul.exception.ErrorCode;
import com.sahabul.exception.NotFoundException;
import com.sahabul.repository.BusinessRepository;
import com.sahabul.service.event.ApplicationDecidedEvent;
import com.sahabul.service.interfaces.IBusinessAdminService;
import com.sahabul.service.interfaces.IPitchService;
import com.sahabul.util.TurkishText;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BusinessAdminServiceImpl implements IBusinessAdminService {

	private final BusinessRepository businessRepository;

	private final IPitchService pitchService;

	private final ApplicationEventPublisher eventPublisher;

	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public PageResponse<BusinessSummaryResponse> list(BusinessStatus status, String search, PageQuery query) {
		PageRequest page = PageRequest.of(query.page(), query.size(), sortOf(status));
		return PageResponse.of(businessRepository.search(status, TurkishText.searchKey(search), page));
	}

	@Override
	@Transactional(readOnly = true)
	public PendingCountResponse countPending() {
		return new PendingCountResponse(businessRepository.countByStatus(BusinessStatus.PENDING));
	}

	@Override
	@Transactional(readOnly = true)
	public BusinessDetailResponse detail(Long businessId) {
		Business business = businessRepository.findWithDetails(businessId)
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
		User owner = business.getOwner();
		District district = business.getDistrict();
		return new BusinessDetailResponse(business.getId(), business.getName(), business.getStatus(),
				owner.getFullName(), owner.getEmail(), business.getPhone(), district.getName(),
				district.getProvince().getName(), business.getAddress(), business.getTaxNumber(),
				business.getRejectionReason(), business.getSubmittedAt(), business.getDecidedAt(),
				pitchService.listStatuses(businessId));
	}

	@Override
	@Transactional
	public void approve(Long businessId) {
		decide(businessId, BusinessStatus.APPROVED, null);
	}

	@Override
	@Transactional
	public void reject(Long businessId, String reason) {
		decide(businessId, BusinessStatus.REJECTED, reason);
	}

	private void decide(Long businessId, BusinessStatus decision, String rejectionReason) {
		Business business = businessRepository.lockById(businessId)
				.orElseThrow(() -> new NotFoundException(ErrorCode.NOT_FOUND));
		if (business.getStatus() != BusinessStatus.PENDING) {
			throw new ConflictException(ErrorCode.APPLICATION_ALREADY_DECIDED);
		}
		business.setStatus(decision);
		business.setRejectionReason(rejectionReason);
		business.setDecidedAt(clock.instant());
		eventPublisher.publishEvent(new ApplicationDecidedEvent(business.getId(), business.getOwner().getId(),
				business.getName(), decision == BusinessStatus.APPROVED));
	}

	/** Eşitlikte kimlik, aynı yönde sıralar. */
	private Sort sortOf(BusinessStatus status) {
		return switch (status) {
			case PENDING -> Sort.by("submittedAt", "id");
			case APPROVED -> Sort.by("name", "id");
			case REJECTED -> Sort.by("decidedAt", "id").descending();
		};
	}

}
