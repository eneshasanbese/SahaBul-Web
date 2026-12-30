package com.sahabul.dto.staff;

import java.time.Instant;

/** Oyuncunun daveti kabul etmesini engelleyen kayıt ve maçı. */
public record BlockerResponse(BlockerType type, String businessName, String pitchName, Instant startsAt) {
}
