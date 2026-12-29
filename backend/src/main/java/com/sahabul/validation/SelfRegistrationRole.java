package com.sahabul.validation;

import com.sahabul.enums.UserRole;
import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Kişinin kayıtta kendisinin seçebildiği roller: oyuncu ve işletme sahibi (FR-02). */
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = SelfRegistrationRole.Rule.class)
public @interface SelfRegistrationRole {

	String message() default "Rol seç.";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

	class Rule implements ConstraintValidator<SelfRegistrationRole, UserRole> {

		@Override
		public boolean isValid(UserRole value, ConstraintValidatorContext context) {
			return value == UserRole.PLAYER || value == UserRole.OWNER;
		}

	}

}
