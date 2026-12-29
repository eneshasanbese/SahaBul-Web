package com.sahabul.dto.pitch;

import com.sahabul.validation.Price;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Dört saatlik fiyat ve akşamın başlangıç saati. İstekte ve cevapta aynı biçimdedir. */
public record PitchPrices(
		@Price BigDecimal weekdayDay,
		@Price BigDecimal weekdayEvening,
		@Price BigDecimal weekendDay,
		@Price BigDecimal weekendEvening,
		@NotNull(message = "Bir saat seç.")
		@Min(value = 0, message = "Bir saat seç.")
		@Max(value = 23, message = "Bir saat seç.") Integer eveningStartHour) {
}
