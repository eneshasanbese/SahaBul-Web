package com.sahabul.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Zorunlu kart numarası: boşluksuz 16 rakam, Luhn kontrolünden geçer (FR-33). */
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ValidCardNumber.Rule.class)
public @interface ValidCardNumber {

	String message() default "Kart numarası geçersiz.";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

	class Rule implements ConstraintValidator<ValidCardNumber, String> {

		@Override
		public boolean isValid(String value, ConstraintValidatorContext context) {
			return value != null && value.matches("[0-9]{16}") && passesLuhn(value);
		}

		/** Baştan başlayarak birer atlanan rakamlar ikiyle çarpılır; toplam 10'un katı olmalıdır. */
		private static boolean passesLuhn(String number) {
			int sum = 0;
			for (int i = 0; i < number.length(); i++) {
				int digit = number.charAt(i) - '0';
				if (i % 2 == 0) {
					digit *= 2;
					// 10 ve üstünde iki rakam toplanır: 14 → 1 + 4 = 14 - 9
					if (digit > 9) {
						digit -= 9;
					}
				}
				sum += digit;
			}
			return sum % 10 == 0;
		}

	}

}
