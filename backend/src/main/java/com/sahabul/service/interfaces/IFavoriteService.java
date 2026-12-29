package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.discovery.PitchCardResponse;

/** Oyuncunun favori sahaları (FR-24). */
public interface IFavoriteService {

	/** Son eklenen baştadır. Oyunculara görünmeyen saha da listede kalır. */
	PageResponse<PitchCardResponse> list(CurrentUser currentUser, PageQuery page);

	/** Saha oyunculara görünmüyorsa {@code NOT_FOUND} hatası verir. Zaten favorideyse bir şey değişmez. */
	void add(CurrentUser currentUser, Long pitchId);

	/** Favoride olmayan sahada hata vermez. */
	void remove(CurrentUser currentUser, Long pitchId);

}
