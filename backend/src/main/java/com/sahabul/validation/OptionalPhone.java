package com.sahabul.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Gönderilmeyebilen ({@code null}) cep telefonu; gönderildiyse {@link ValidPhone} kuralına uyar. */
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = OptionalPhone.Rule.class)
public @interface OptionalPhone {

	String message() default ValidPhone.MESSAGE;

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

	class Rule implements ConstraintValidator<OptionalPhone, String> {

		private final ValidPhone.Rule phoneRule = new ValidPhone.Rule();

		@Override
		public boolean isValid(String value, ConstraintValidatorContext context) {
			return value == null || phoneRule.isValid(value, context);
		}

	}

}
