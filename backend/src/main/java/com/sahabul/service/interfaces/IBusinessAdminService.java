package com.sahabul.service.interfaces;

import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.business.BusinessDetailResponse;
import com.sahabul.dto.business.BusinessSummaryResponse;
import com.sahabul.dto.business.PendingCountResponse;
import com.sahabul.enums.BusinessStatus;

/** Yöneticinin işletme ve başvuru işlemleri. */
public interface IBusinessAdminService {

	/** Sıra duruma göre değişir. {@code search} boşsa ad araması yapılmaz. */
	PageResponse<BusinessSummaryResponse> list(BusinessStatus status, String search, PageQuery query);

	PendingCountResponse countPending();

	BusinessDetailResponse detail(Long businessId);

	/** Bekleyen başvuruyu onaylar ve sahibine bildirir. */
	void approve(Long businessId);

	/** Bekleyen başvuruyu gerekçesiyle reddeder ve sahibine bildirir. */
	void reject(Long businessId, String reason);

}
