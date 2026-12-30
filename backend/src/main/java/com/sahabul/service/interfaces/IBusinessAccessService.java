package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;

/** Sahibin ve çalışanın hangi işletmede, hangi sahada işlem yapabildiği (FR-10, FR-70). */
public interface IBusinessAccessService {

	/**
	 * Sahibin onaylı işletmesi veya çalışanın şu an çalıştığı işletme. İşletme onaylı değilse
	 * {@code BUSINESS_NOT_APPROVED}, çalışanın sahibi askıdaysa {@code OWNER_SUSPENDED} hatası verir.
	 */
	Long businessId(CurrentUser currentUser);

	/** Saha yoksa {@code NOT_FOUND}, başka işletmeninse {@code ACCESS_DENIED} hatası verir. */
	void requirePitch(CurrentUser currentUser, Long pitchId);

	/** {@link #requirePitch}'in hata vermeyen hâli. Sahip ve çalışan dışındaki rolde {@code false}'tur. */
	boolean canManage(CurrentUser currentUser, Long pitchId);

	/** {@link #businessId} gibi; çalışanın sahibi askıdaysa da işletmeyi döndürür (FR-70). */
	Long calendarBusinessId(CurrentUser currentUser);

	/**
	 * Takvimi görme yetkisi. Yöneticiye her saha, sahip ve çalışana {@link #calendarBusinessId}'nin sahaları açıktır.
	 * Saha yoksa {@code NOT_FOUND}, başka işletmeninse {@code ACCESS_DENIED} hatası verir.
	 */
	void requireCalendar(CurrentUser currentUser, Long pitchId);

}
