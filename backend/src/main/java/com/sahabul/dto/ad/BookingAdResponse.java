package com.sahabul.dto.ad;

import com.sahabul.enums.AdStatus;

/** Rezervasyonun açık veya dolmuş ilanı; {@code openCount} bütün satırlarda kalan yerdir. */
public record BookingAdResponse(Long id, AdStatus status, int openCount) {
}
