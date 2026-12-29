package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.business.ApplicationRequest;
import com.sahabul.dto.business.BusinessRequest;
import com.sahabul.dto.business.BusinessResponse;
import java.util.Optional;

/** Sahibin kendi işletmesi. */
public interface IBusinessService {

	/** Sahip hiç başvurmadıysa boştur. */
	Optional<BusinessResponse> find(CurrentUser currentUser);

	/** İlk başvuruyu kaydeder veya reddedilen başvuruyu yeniden gönderir. */
	BusinessResponse apply(CurrentUser currentUser, ApplicationRequest request);

	/** Onaylı işletmenin bilgilerini değiştirir. */
	BusinessResponse update(CurrentUser currentUser, BusinessRequest request);

	/** Sahibin onaylı işletmesinin kimliği; işletme onaylı değilse {@code BUSINESS_NOT_APPROVED} hatası verir. */
	Long approvedBusinessId(Long ownerId);

}
