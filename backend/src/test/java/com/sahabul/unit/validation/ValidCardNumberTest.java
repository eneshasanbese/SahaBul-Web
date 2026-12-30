package com.sahabul.unit.validation;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.validation.ValidCardNumber;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Kart numarası 16 rakamdır ve Luhn kontrolünden geçer. Hata yoksa sonuç boş küme olur. */
class ValidCardNumberTest {

	record CardForm(@ValidCardNumber String cardNumber) {
	}

	private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

	@ParameterizedTest
	@ValueSource(strings = {"4111111111111111", "4000000000009995", "4000000000000002", "5555555555554444"})
	@DisplayName("Luhn'a uyan 16 haneli numara kabul edilir (FR-33)")
	void acceptsValidNumber(String cardNumber) {
		assertThat(validator.validate(new CardForm(cardNumber))).isEmpty();
	}

	@ParameterizedTest
	@NullSource
	// Sırayla: boş, Luhn'a uymayan iki numara, boşluklu, 15 hane, 17 hane, harfli, Arap rakamlı
	@ValueSource(strings = {"", "4111111111111112", "1411111111111111", "4111 1111 1111 1111", "411111111111116",
			"41111111111111113", "411111111111111a", "٤١١١١١١١١١١١١١١١"})
	@DisplayName("Eksik, fazla, boşluklu veya Luhn'a uymayan numara reddedilir (FR-33)")
	void rejectsInvalidNumber(String cardNumber) {
		Set<ConstraintViolation<CardForm>> errors = validator.validate(new CardForm(cardNumber));

		assertThat(errors).extracting("message").containsExactly("Kart numarası geçersiz.");
	}

}
