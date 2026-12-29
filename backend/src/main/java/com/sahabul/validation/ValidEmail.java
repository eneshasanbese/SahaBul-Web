package com.sahabul.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Zorunlu e-posta: {@code ad@alan.uzantı}, en çok 254 karakter. Baştaki ve sondaki boşluk sayılmaz. */
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ValidEmail.Rule.class)
public @interface ValidEmail {

	String message() default "Geçerli bir e-posta yaz.";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

	class Rule implements ConstraintValidator<ValidEmail, String> {

		private static final int MAX_LENGTH = 254;

		/** Alan adı noktayla ayrılmış en az iki parçadır. */
		private static final String PATTERN = "[^\\s@]+@[^\\s@.]+(\\.[^\\s@.]+)+";

		@Override
		public boolean isValid(String value, ConstraintValidatorContext context) {
			if (value == null) {
				return false;
			}
			String email = value.trim();
			return email.length() <= MAX_LENGTH && email.matches(PATTERN);
		}

	}

}
