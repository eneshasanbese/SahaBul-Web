package com.sahabul.unit.validation;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.validation.ValidBusinessPhone;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class BusinessPhoneTest {

	record PhoneForm(@ValidBusinessPhone String phone) {
	}

	private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

	@ParameterizedTest
	@ValueSource(strings = {"+902160000000", "+903120000000", "+904120000000", "+905000000000", "+908500000000"})
	@DisplayName("Sabit hat, cep telefonu ve 0850 numarası kabul edilir (FR-11)")
	void acceptsBusinessPhone(String phone) {
		assertThat(validator.validate(new PhoneForm(phone))).isEmpty();
	}

	@ParameterizedTest
	@NullSource
	// Son iki numarada bir hane eksik ve bir hane fazladır
	@ValueSource(strings = {"", "+90500000000", "+9050000000000"})
	@DisplayName("Numara boşsa veya cep telefonunun hanesi yanlışsa cep telefonu yazısı çıkar (FR-11)")
	void explainsMobileRule(String phone) {
		Set<ConstraintViolation<PhoneForm>> errors = validator.validate(new PhoneForm(phone));

		assertThat(errors).extracting("message").containsExactly("Cep telefonu 5 ile başlar ve 10 hanedir.");
	}

	@ParameterizedTest
	@ValueSource(strings = {
			// Yanlış başlangıç
			"+901160000000", "+906160000000", "+907160000000", "+909160000000", "+908510000000", "+908000000000",
			// Eksik ve fazla hane
			"+90216000000", "+9021600000000", "+90850000000", "+9085000000000",
			// +90 yok veya rakam dışında karakter var
			"2160000000", "02160000000", "+90216000000a", "+90 216 000 00 00"
	})
	@DisplayName("Biçimi yanlış diğer numaralarda sabit hat yazısı çıkar (FR-11)")
	void explainsLandlineRule(String phone) {
		Set<ConstraintViolation<PhoneForm>> errors = validator.validate(new PhoneForm(phone));

		assertThat(errors).extracting("message")
				.containsExactly("Sabit hat 2, 3 veya 4 ile, 0850 numarası 850 ile başlar.");
	}

}
