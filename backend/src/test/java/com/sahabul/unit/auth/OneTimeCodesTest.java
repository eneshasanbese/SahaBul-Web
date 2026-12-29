package com.sahabul.unit.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.auth.OneTimeCodes;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OneTimeCodesTest {

	@Test
	@DisplayName("Kod her zaman 6 hanedir, baştaki sıfırlar korunur (FR-04)")
	void generatesSixDigits() {
		// Kodların onda biri 0 ile başlar; 200 kodun içinde böylesi mutlaka çıkar
		for (int i = 0; i < 200; i++) {
			assertThat(OneTimeCodes.generate()).matches("[0-9]{6}");
		}
	}

}
