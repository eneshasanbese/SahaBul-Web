package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.pitch.PitchDetailResponse;
import com.sahabul.dto.pitch.PitchPrices;
import com.sahabul.dto.pitch.PitchRequest;
import com.sahabul.dto.pitch.PitchStatusResponse;
import com.sahabul.dto.pitch.PitchSummaryResponse;
import java.util.List;

/** Sahibin ve çalışanın kendi işletmesindeki sahaları yönetmesi. */
public interface IPitchService {

	List<PitchSummaryResponse> list(CurrentUser currentUser);

	PitchDetailResponse detail(CurrentUser currentUser, Long pitchId);

	/** Yeni saha yayında başlamaz (FR-15). */
	PitchDetailResponse add(CurrentUser currentUser, PitchRequest request);

	PitchDetailResponse update(CurrentUser currentUser, Long pitchId, PitchRequest request);

	/** Yapılmış rezervasyonların fiyatı değişmez (FR-19). */
	PitchDetailResponse updatePrices(CurrentUser currentUser, Long pitchId, PitchPrices prices);

	/** Eksiği olan saha da yayına alınır; eksiği durumunda yazar. */
	PitchDetailResponse publish(CurrentUser currentUser, Long pitchId);

	/** Gelecek rezervasyon varsa {@code PITCH_HAS_BOOKINGS} hatası verir (FR-21). */
	PitchDetailResponse unpublish(CurrentUser currentUser, Long pitchId);

	/** Yöneticinin gördüğü saha satırları, ekleniş sırasıyla. */
	List<PitchStatusResponse> listStatuses(Long businessId);

}
