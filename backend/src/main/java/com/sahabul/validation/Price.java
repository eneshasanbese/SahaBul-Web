package com.sahabul.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.math.BigDecimal;

/** Zorunlu saatlik fiyat (FR-17). */
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = Price.Rule.class)
public @interface Price {

	String message() default "Geçerli bir fiyat yaz.";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

	class Rule implements ConstraintValidator<Price, BigDecimal> {

		/** Tablodaki {@code numeric(10,2)} alanına sığan en uzun tam kısım. */
		private static final int MAX_INTEGER_DIGITS = 8;

		private static final int MAX_DECIMAL_DIGITS = 2;

		@Override
		public boolean isValid(BigDecimal value, ConstraintValidatorContext context) {
			if (value == null) {
				return reject(context, "Fiyatı yaz.");
			}
			if (value.signum() <= 0) {
				return reject(context, "Fiyat 0'dan büyük olmalı.");
			}
			return value.scale() <= MAX_DECIMAL_DIGITS && value.precision() - value.scale() <= MAX_INTEGER_DIGITS;
		}

		private boolean reject(ConstraintValidatorContext context, String message) {
			context.disableDefaultConstraintViolation();
			context.buildConstraintViolationWithTemplate(message).addConstraintViolation();
			return false;
		}

	}

}
