package com.sahabul.unit.auth;

import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sahabul.auth.AccessRule;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

class AccessRuleTest {

	@Test
	@DisplayName("Kapalı adresin kuralı, rol yazılmadan oluşturulamaz (FR-10)")
	void rejectsClosedAddressWithoutRole() {
		assertThrows(IllegalArgumentException.class, () -> AccessRule.allow(HttpMethod.GET, "/api/bookings"));
	}

}
