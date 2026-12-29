package com.sahabul.unit.discovery;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.dto.discovery.PitchSearchQuery;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PitchSearchQueryTest {

	private static final LocalDate DATE = LocalDate.of(2026, 12, 26);

	private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

	@Test
	@DisplayName("Filtresiz arama ve bütün filtreleri dolu arama kabul edilir (FR-22)")
	void acceptsQuery() {
		assertThat(messages(new PitchSearchQuery(null, null, null, null, null, null, null, null))).isEmpty();
		assertThat(messages(new PitchSearchQuery("saha", 34L, 1L, DATE, 23, new BigDecimal("0"),
				new BigDecimal("99999999.99"), 5))).isEmpty();
	}

	@Test
	@DisplayName("Tarih ve saat birlikte seçilir (FR-22)")
	void needsDateWithHour() {
		assertThat(messages(withSlot(34L, DATE, null))).containsExactly("Tarih ve saati birlikte seç.");
		assertThat(messages(withSlot(34L, null, 20))).containsExactly("Tarih ve saati birlikte seç.");
	}

	@Test
	@DisplayName("Tarih ve saat için il seçilmiş olmalıdır (FR-22)")
	void needsProvinceForSlot() {
		assertThat(messages(withSlot(null, DATE, 20))).containsExactly("Tarih ve saat için önce il seç.");
	}

	@ParameterizedTest
	@ValueSource(ints = {-1, 24})
	@DisplayName("Saat 0 ile 23 arasındadır (FR-22)")
	void rejectsWrongHour(int hour) {
		assertThat(messages(withSlot(34L, DATE, hour))).containsExactly("Bir saat seç.");
	}

	@ParameterizedTest
	@ValueSource(strings = {"-1", "100000000", "10.999"})
	@DisplayName("Eksi, 8 haneden uzun veya 2'den çok kuruş haneli fiyat reddedilir (FR-22)")
	void rejectsWrongPrice(BigDecimal price) {
		assertThat(messages(withPrices(price, null))).containsExactly("Geçerli bir fiyat yaz.");
		assertThat(messages(withPrices(null, price))).containsExactly("Geçerli bir fiyat yaz.");
	}

	@Test
	@DisplayName("En çok fiyat, en az fiyattan küçük olamaz; eşit olabilir (FR-22)")
	void comparesPrices() {
		assertThat(messages(withPrices(new BigDecimal("100"), new BigDecimal("99.99"))))
				.containsExactly("En çok fiyat, en az fiyattan küçük olamaz.");
		assertThat(messages(withPrices(new BigDecimal("100"), new BigDecimal("100.00")))).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 6})
	@DisplayName("Puan 1 ile 5 arasındadır (FR-22)")
	void rejectsWrongRating(int rating) {
		assertThat(messages(new PitchSearchQuery(null, null, null, null, null, null, null, rating)))
				.containsExactly("Geçerli bir puan seç.");
	}

	// Yardımcılar

	private PitchSearchQuery withSlot(Long provinceId, LocalDate date, Integer hour) {
		return new PitchSearchQuery(null, provinceId, null, date, hour, null, null, null);
	}

	private PitchSearchQuery withPrices(BigDecimal minPrice, BigDecimal maxPrice) {
		return new PitchSearchQuery(null, null, null, null, null, minPrice, maxPrice, null);
	}

	private List<String> messages(PitchSearchQuery query) {
		return validator.validate(query).stream().map(ConstraintViolation::getMessage).toList();
	}

}
