package com.sahabul.e2e.agent.account;

import com.sahabul.entity.User;
import com.sahabul.enums.UserRole;
import com.sahabul.support.BrowserTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SignUpEmailAlreadyRegisteredE2ETest extends BrowserTestBase {

	@Test
	@DisplayName("Kayıt formunda kayıtlı e-posta girildiğinde ilgili hata mesajı gösterilir (FR-01)")
	void rejectsAlreadyRegisteredEmail() {
		User existing = testUsers.create(UserRole.PLAYER);
		open("/register");
		type("field-fullName", "Örnek Kişi");
		type("field-email", existing.getEmail());
		type("field-phone", "5000000002");
		type("field-password", PASSWORD);
		click("submit");
		waitForText("error-email", "Bu e-posta adresiyle kayıtlı bir hesap var.");
	}

}
