package com.sahabul.service.interfaces;

import com.sahabul.entity.PlayerAd;
import com.sahabul.enums.AdCloseReason;

/** İlanı kapatan ortak işlemler. Çağıranın transaction'ında çalışır; transaction yoksa hata verir. */
public interface IAdClosingService {

	/** Kapanmamış ilanı kapatır. İlanı çağıran kilitlemiş olmalıdır. */
	void close(PlayerAd ad, AdCloseReason reason);

	/** İptal edilen rezervasyonun ilanını kapatır; açık veya dolmuş ilanı yoksa bir şey yapmaz (FR-55). */
	void bookingCancelled(Long bookingId);

}
