package com.sahabul.service.interfaces;

import com.sahabul.entity.PlayerAd;
import com.sahabul.enums.AdCloseReason;

/** İlanı kapatan ortak işlemler. Çağıranın transaction'ında çalışır; transaction yoksa hata verir. */
public interface IAdClosingService {

	/**
	 * Kapanmamış ilanı kapatır, cevap bekleyen istekleri düşürür ve sahiplerine bildirir. İlanı çağıran kilitlemiş
	 * olmalıdır.
	 */
	void close(PlayerAd ad, AdCloseReason reason);

	/**
	 * İptal edilen rezervasyonun açık veya dolmuş ilanını kapatır (FR-55). Kabul edilmiş oyunculara, ilan daha önce
	 * kapanmış olsa da maçın iptalini bildirir (FR-58).
	 */
	void bookingCancelled(Long bookingId);

	/**
	 * Askıya alınan oyuncunun açık ve dolmuş ilanlarını kapatır, başkalarının ilanlarında cevap bekleyen isteklerini
	 * düşürür (FR-71). Kullanıcıyı çağıran kilitlemiş olmalıdır.
	 */
	void playerSuspended(Long playerId);

}
