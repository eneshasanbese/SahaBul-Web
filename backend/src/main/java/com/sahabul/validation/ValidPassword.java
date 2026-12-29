package com.sahabul.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.nio.charset.StandardCharsets;

/** Yeni belirlenen parola (FR-03). Giriş gibi var olan parolanın sorulduğu yerlerde kullanılmaz. */
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ValidPassword.Rule.class)
public @interface ValidPassword {

	String message() default "Parola en az 8 karakter olmalı; bir harf ve bir rakam içermeli.";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

	class Rule implements ConstraintValidator<ValidPassword, String> {

		private static final int MIN_LENGTH = 8;

		/** BCrypt daha uzun parolayı işlemez. Türkçeye özgü harf 2 bayttır. */
		private static final int MAX_BYTES = 72;

		@Override
		public boolean isValid(String value, ConstraintValidatorContext context) {
			if (value == null || value.length() < MIN_LENGTH || !hasLetter(value) || !hasDigit(value)) {
				return false;
			}
			if (value.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
				context.disableDefaultConstraintViolation();
				context.buildConstraintViolationWithTemplate("Parola çok uzun.").addConstraintViolation();
				return false;
			}
			return true;
		}

		private boolean hasLetter(String value) {
			return value.chars().anyMatch(Character::isLetter);
		}

		private boolean hasDigit(String value) {
			return value.chars().anyMatch(character -> character >= '0' && character <= '9');
		}

	}

}
