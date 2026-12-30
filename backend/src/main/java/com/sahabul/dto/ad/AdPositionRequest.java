package com.sahabul.dto.ad;

import com.sahabul.enums.PlayerLevel;
import com.sahabul.enums.PlayerPosition;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;

/** İlanda aranan oyuncu satırı (FR-48, FR-49). */
public record AdPositionRequest(
		@NotNull(message = "Mevki seç.") PlayerPosition position,
		@NotNull(message = "Seviye seç.") PlayerLevel level,
		@NotNull(message = "Kaç kişi aradığını yaz.")
		@Min(value = 1, message = "Kişi sayısı 1 ile 10 arasında olmalı.")
		@Max(value = 10, message = "Kişi sayısı 1 ile 10 arasında olmalı.") Integer neededCount,
		@NotNull(message = "Ücreti yaz. Ücretsizse 0 yaz.")
		@PositiveOrZero(message = "Geçerli bir ücret yaz.")
		@Digits(integer = 8, fraction = 2, message = "Geçerli bir ücret yaz.") BigDecimal feePerPerson) {
}
