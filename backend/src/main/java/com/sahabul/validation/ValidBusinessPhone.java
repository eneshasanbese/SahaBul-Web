package com.sahabul.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Zorunlu işletme telefonu: cep telefonu, sabit hat veya 0850 numarası (FR-11). */
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ValidBusinessPhone.Rule.class)
public @interface ValidBusinessPhone {

	String message() default "Sabit hat 2, 3 veya 4 ile, 0850 numarası 850 ile başlar.";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

	class Rule implements ConstraintValidator<ValidBusinessPhone, String> {

		/** {@code +90} ve ardından 2, 3, 4 veya 5 ile ya da 850 ile başlayan 10 hane. */
		private static final String PATTERN = "\\+90([2-5][0-9]{9}|850[0-9]{7})";

		@Override
		public boolean isValid(String value, ConstraintValidatorContext context) {
			if (value != null && value.matches(PATTERN)) {
				return true;
			}
			// Ekranda seçili gelen tür cep telefonudur; boş numarada onun yazısı çıkar
			if (value == null || value.isBlank() || value.startsWith("+905")) {
				context.disableDefaultConstraintViolation();
				context.buildConstraintViolationWithTemplate("Cep telefonu 5 ile başlar ve 10 hanedir.")
						.addConstraintViolation();
			}
			return false;
		}

	}

}
