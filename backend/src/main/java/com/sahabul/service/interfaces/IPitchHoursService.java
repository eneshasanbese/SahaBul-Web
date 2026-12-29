package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.hours.WorkingHoursRequest;
import com.sahabul.dto.hours.WorkingHoursResponse;
import com.sahabul.service.schedule.PitchHours;
import java.util.Collection;
import java.util.Map;

public interface IPitchHoursService {

	WorkingHoursResponse get(CurrentUser currentUser, Long pitchId);

	/**
	 * Yedi günün saatlerini verilen tarihten başlatır; eski saatler saklanır. Yeni saatlerin dışında kalan
	 * rezervasyon varsa {@code PITCH_HAS_BOOKINGS} hatası verir (FR-21).
	 */
	WorkingHoursResponse save(CurrentUser currentUser, Long pitchId, WorkingHoursRequest request);

	/**
	 * Verilen her sahanın saatleri, tek sorguyla. Yetki kontrol etmez. Saati değiştiren veya saat ayıran işlem
	 * önce sahayı kilitler, sonra bunu çağırır.
	 */
	Map<Long, PitchHours> load(Collection<Long> pitchIds);

}
