package com.sahabul.dto.discovery;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Saha aramasının filtreleri (FR-22). Hepsi isteğe bağlıdır; gönderilmeyen null'dır. */
public record PitchSearchQuery(
		String search,
		Long provinceId,
		Long districtId,
		LocalDate date,
		@Min(value = 0, message = "Bir saat seç.")
		@Max(value = 23, message = "Bir saat seç.") Integer hour,
		@PositiveOrZero(message = "Geçerli bir fiyat yaz.")
		@Digits(integer = 8, fraction = 2, message = "Geçerli bir fiyat yaz.") BigDecimal minPrice,
		@PositiveOrZero(message = "Geçerli bir fiyat yaz.")
		@Digits(integer = 8, fraction = 2, message = "Geçerli bir fiyat yaz.") BigDecimal maxPrice,
		@Min(value = 1, message = "Geçerli bir puan seç.")
		@Max(value = 5, message = "Geçerli bir puan seç.") Integer minRating) {

	@AssertTrue(message = "Tarih ve saati birlikte seç.")
	public boolean isDateWithHour() {
		return (date == null) == (hour == null);
	}

	@AssertTrue(message = "Tarih ve saat için önce il seç.")
	public boolean isProvinceForSlot() {
		return provinceId != null || date == null && hour == null;
	}

	@AssertTrue(message = "En çok fiyat, en az fiyattan küçük olamaz.")
	public boolean isPriceRange() {
		return minPrice == null || maxPrice == null || minPrice.compareTo(maxPrice) <= 0;
	}

	/** Fiyat, aranan aralıkta mı? Sınırlar aralığa dahildir. */
	public boolean includesPrice(BigDecimal price) {
		return (minPrice == null || price.compareTo(minPrice) >= 0)
				&& (maxPrice == null || price.compareTo(maxPrice) <= 0);
	}

}
