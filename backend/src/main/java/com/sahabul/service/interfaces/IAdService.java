package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.ad.AdCardResponse;
import com.sahabul.dto.ad.AdDetailResponse;
import com.sahabul.dto.ad.AdRequest;
import com.sahabul.dto.ad.AdSearchQuery;
import com.sahabul.dto.ad.BookingAdResponse;
import com.sahabul.entity.PlayerAd;
import java.util.Collection;
import java.util.Map;

/** Oyuncu ilanları. Durum her cevapta ilanın geçerli durumudur ({@code AdRule.status}). */
public interface IAdService {

	/** Başkalarının açık ilanları (FR-50). */
	PageResponse<AdCardResponse> search(CurrentUser currentUser, AdSearchQuery query, PageQuery page);

	/** Oyuncunun açtığı bütün ilanlar (FR-73). */
	PageResponse<AdCardResponse> listOwn(CurrentUser currentUser, PageQuery page);

	/** Kapanmış ilanı yalnız sahibi ve ona istek göndermiş oyuncu görür; başkası {@code NOT_FOUND} hatası alır. */
	AdDetailResponse detail(CurrentUser currentUser, Long adId);

	/** Oyuncu kendi kesinleşmiş rezervasyonuna ilan açar (FR-48). */
	AdDetailResponse open(CurrentUser currentUser, AdRequest request);

	/** Oyuncu kendi ilanını kapatır. Zaten kapanmış ilanda hiçbir şey değişmez. */
	AdDetailResponse close(CurrentUser currentUser, Long adId);

	/**
	 * İlanın kartı; kapanmış ilanda da döner. İlanın rezervasyonu, sahası, işletmesi ve ilçesi okunmuş olmalıdır.
	 */
	AdCardResponse card(PlayerAd ad);

	/** Verilen rezervasyonlardan açık veya dolmuş ilanı olanlar; anahtar rezervasyonun kimliğidir. */
	Map<Long, BookingAdResponse> activeAds(Collection<Long> bookingIds);

}
