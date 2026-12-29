package com.sahabul.unit.validation;

import static org.assertj.core.api.Assertions.assertThat;

import com.sahabul.enums.UserRole;
import com.sahabul.validation.SelfRegistrationRole;
import com.sahabul.validation.ValidEmail;
import com.sahabul.validation.ValidPassword;
import com.sahabul.validation.ValidPhone;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Hesap alanlarının doğrulama kuralları. Hata yoksa sonuç boş küme olur. */
class AccountValidationTest {

	record EmailForm(@ValidEmail String email) {
	}

	record PhoneForm(@ValidPhone String phone) {
	}

	record PasswordForm(@ValidPassword String password) {
	}

	record RoleForm(@SelfRegistrationRole UserRole role) {
	}

	private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

	// E-posta

	@ParameterizedTest
	@ValueSource(strings = {"oyuncu@example.com", " oyuncu@example.com ", "ad.soyad+saha@posta.example.com"})
	@DisplayName("Doğru biçimdeki e-posta kabul edilir (FR-01)")
	void acceptsValidEmail(String email) {
		assertThat(validator.validate(new EmailForm(email))).isEmpty();
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = {"", "oyuncu", "oyuncu@example", "@example.com", "oyuncu@.com", "iki kelime@example.com", "a@b@example.com"})
	@DisplayName("Biçimi yanlış e-posta reddedilir (FR-01)")
	void rejectsInvalidEmail(String email) {
		Set<ConstraintViolation<EmailForm>> errors = validator.validate(new EmailForm(email));

		assertThat(errors).extracting("message").containsExactly("Geçerli bir e-posta yaz.");
	}

	@Test
	@DisplayName("254 karakterden uzun e-posta reddedilir (FR-01)")
	void rejectsLongEmail() {
		// "@example.com" 12 karakterdir: 242 + 12 = 254, 243 + 12 = 255
		String longestEmail = "a".repeat(242) + "@example.com";
		String tooLongEmail = "a".repeat(243) + "@example.com";

		assertThat(validator.validate(new EmailForm(longestEmail))).isEmpty();
		assertThat(validator.validate(new EmailForm(tooLongEmail))).hasSize(1);
	}

	// Telefon

	@Test
	@DisplayName("+905 ile başlayan 10 haneli numara kabul edilir (FR-01)")
	void acceptsMobilePhone() {
		assertThat(validator.validate(new PhoneForm("+905550000001"))).isEmpty();
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = {"", "5550000001", "05550000001", "+90555000000", "+9055500000011", "+902120000001", "+90555000000a"})
	@DisplayName("Cep telefonu biçiminde olmayan numara reddedilir (FR-01)")
	void rejectsInvalidPhone(String phone) {
		Set<ConstraintViolation<PhoneForm>> errors = validator.validate(new PhoneForm(phone));

		assertThat(errors).extracting("message").containsExactly("Cep telefonu 5 ile başlar ve 10 hanedir.");
	}

	// Parola

	@ParameterizedTest
	@ValueSource(strings = {"parola12", "şifremğü1", "12345678a"})
	@DisplayName("En az 8 karakterli, harf ve rakam içeren parola kabul edilir (FR-03)")
	void acceptsValidPassword(String password) {
		assertThat(validator.validate(new PasswordForm(password))).isEmpty();
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = {"", "parola1", "sadeceharf", "1234567890"})
	@DisplayName("Kısa, harfsiz veya rakamsız parola reddedilir (FR-03)")
	void rejectsWeakPassword(String password) {
		Set<ConstraintViolation<PasswordForm>> errors = validator.validate(new PasswordForm(password));

		assertThat(errors).extracting("message")
				.containsExactly("Parola en az 8 karakter olmalı; bir harf ve bir rakam içermeli.");
	}

	@Test
	@DisplayName("Parola en çok 72 bayttır; Türkçeye özgü harf 2 bayt sayılır (FR-03)")
	void limitsPasswordBytes() {
		// "a1" 2 bayt, 35 tane "ş" 70 bayt: toplam 72
		String longestPassword = "a1" + "ş".repeat(35);
		String tooLongPassword = longestPassword + "a";

		assertThat(validator.validate(new PasswordForm(longestPassword))).isEmpty();
		assertThat(validator.validate(new PasswordForm(tooLongPassword))).extracting("message")
				.containsExactly("Parola çok uzun.");
	}

	// Rol

	@ParameterizedTest
	@EnumSource(names = {"PLAYER", "OWNER"})
	@DisplayName("Kayıtta oyuncu veya işletme sahibi seçilebilir (FR-02)")
	void acceptsSelfRegistrationRoles(UserRole role) {
		assertThat(validator.validate(new RoleForm(role))).isEmpty();
	}

	@ParameterizedTest
	@NullSource
	@EnumSource(names = {"EMPLOYEE", "ADMIN"})
	@DisplayName("Kayıtta çalışan veya yönetici seçilemez, rol boş bırakılamaz (FR-02)")
	void rejectsOtherRoles(UserRole role) {
		assertThat(validator.validate(new RoleForm(role))).hasSize(1);
	}

}
