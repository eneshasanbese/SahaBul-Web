package com.sahabul.unit.health;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.controller.impl.HealthControllerImpl;
import com.sahabul.dto.HealthResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class HealthControllerImplTest {

	@Test
	@DisplayName("Sağlık cevabının durumu UP'tır")
	void healthReturnsUp() {
		HealthControllerImpl controller = new HealthControllerImpl();

		HealthResponse response = controller.health();

		assertThat(response.status()).isEqualTo("UP");
	}

}
