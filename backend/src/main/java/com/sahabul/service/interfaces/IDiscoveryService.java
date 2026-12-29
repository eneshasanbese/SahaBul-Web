package com.sahabul.service.interfaces;

import com.sahabul.auth.CurrentUser;
import com.sahabul.dto.PageQuery;
import com.sahabul.dto.PageResponse;
import com.sahabul.dto.discovery.DaySlotsResponse;
import com.sahabul.dto.discovery.PitchCardResponse;
import com.sahabul.dto.discovery.PitchPageResponse;
import com.sahabul.dto.discovery.PitchSearchQuery;
import java.time.LocalDate;

/** Saha arama ve saha sayfası. Yalnız oyunculara görünen sahaları verir. */
public interface IDiscoveryService {

	/** Tarih ve saat verildiyse yalnız o saati boş olan sahalar. */
	PageResponse<PitchCardResponse> search(PitchSearchQuery query, PageQuery page);

	/** {@code currentUser}, girişsiz istekte null'dır. */
	PitchPageResponse page(CurrentUser currentUser, Long pitchId);

	/** Sahanın verilen günde başlamamış saatleri; tarih null ise bugün. */
	DaySlotsResponse slots(Long pitchId, LocalDate date);

}
