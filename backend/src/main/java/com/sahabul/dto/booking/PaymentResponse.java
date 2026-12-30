package com.sahabul.dto.booking;

import com.sahabul.enums.DeclineReason;
import com.sahabul.enums.PaymentStatus;

/** Ödeme denemesinin sonucu; {@code declineReason} yalnız kart reddedildiyse doludur. */
public record PaymentResponse(PaymentStatus status, DeclineReason declineReason) {
}
