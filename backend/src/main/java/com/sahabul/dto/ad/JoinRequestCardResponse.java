package com.sahabul.dto.ad;

import com.sahabul.enums.JoinRequestStatus;
import com.sahabul.enums.PlayerLevel;
import com.sahabul.enums.PlayerPosition;
import java.time.Instant;

/** İsteklerim listesindeki kart (FR-73). İlan sahibinin adı ve telefonu bulunmaz. */
public record JoinRequestCardResponse(Long id, Long adId, JoinRequestStatus status, boolean matchCancelled,
		String businessName, String pitchName, String districtName, Instant startsAt, PlayerPosition position,
		PlayerLevel level) {
}
