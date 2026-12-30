package com.sahabul.dto.ad;

import com.sahabul.enums.PlayerLevel;
import com.sahabul.enums.PlayerPosition;
import java.math.BigDecimal;

/** İlanın satırı; {@code openCount}: kabul edilenlerden sonra kalan yer. */
public record AdPositionResponse(Long id, PlayerPosition position, PlayerLevel level, int neededCount, int openCount,
		BigDecimal feePerPerson) {
}
