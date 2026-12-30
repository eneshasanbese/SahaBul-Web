package com.sahabul.unit.validation;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.validation.OptionalPhone;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class OptionalPhoneTest {

	private final OptionalPhone.Rule rule = new OptionalPhone.Rule();

	@Test
	@DisplayName("Telefon gönderilmeyebilir, gönderilen doğru numara kabul edilir (FR-67)")
	void acceptsMissingAndValidPhone() {
		assertThat(rule.isValid(null, null)).isTrue();
		assertThat(rule.isValid("+905550000001", null)).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "05550000001", "+902160000000", "+90555000000"})
	@DisplayName("Gönderilen numara cep telefonu değilse reddedilir (FR-01)")
	void rejectsInvalidPhone(String phone) {
		assertThat(rule.isValid(phone, null)).isFalse();
	}

}
