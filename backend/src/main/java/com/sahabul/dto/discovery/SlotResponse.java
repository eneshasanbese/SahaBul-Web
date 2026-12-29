package com.sahabul.dto.discovery;

import java.math.BigDecimal;
import java.time.Instant;

/** Saha sayfasındaki bir saat. Dolu saatin nedeni ve kimin aldığı bildirilmez. */
public record SlotResponse(Instant startsAt, BigDecimal price, boolean available) {
}
