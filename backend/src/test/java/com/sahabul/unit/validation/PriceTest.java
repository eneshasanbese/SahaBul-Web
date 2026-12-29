package com.sahabul.unit.validation;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.validation.Price;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PriceTest {

	record PriceForm(@Price BigDecimal price) {
	}

	private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

	@ParameterizedTest
	@ValueSource(strings = {"0.01", "900", "1500.5", "99999999.99"})
	@DisplayName("0'dan büyük, en çok 8 haneli ve 2 kuruş haneli fiyat kabul edilir (FR-17)")
	void acceptsPrice(String price) {
		assertThat(validator.validate(new PriceForm(new BigDecimal(price)))).isEmpty();
	}

	@Test
	@DisplayName("Fiyat boş bırakılamaz (FR-17)")
	void rejectsMissingPrice() {
		assertMessage(null, "Fiyatı yaz.");
	}

	@ParameterizedTest
	@ValueSource(strings = {"0", "0.00", "-1", "-1.234"})
	@DisplayName("0 ve eksi fiyat reddedilir (FR-17)")
	void rejectsZeroAndNegative(String price) {
		assertMessage(new BigDecimal(price), "Fiyat 0'dan büyük olmalı.");
	}

	@ParameterizedTest
	@ValueSource(strings = {"1.234", "0.001", "100000000", "1e9"})
	@DisplayName("3 kuruş haneli ve 9 haneli fiyat reddedilir (FR-17)")
	void rejectsTooManyDigits(String price) {
		assertMessage(new BigDecimal(price), "Geçerli bir fiyat yaz.");
	}

	private void assertMessage(BigDecimal price, String message) {
		assertThat(validator.validate(new PriceForm(price))).extracting("message").containsExactly(message);
	}

}
