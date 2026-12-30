package com.sahabul.validation;

import com.sahabul.util.TurkeyTime;
import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.Clock;
import java.time.YearMonth;
import lombok.RequiredArgsConstructor;

/** Zorunlu son kullanma tarihi: AA/YY biçimindedir ve geçmemiştir; içinde bulunulan ay geçerlidir (FR-33). */
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ValidCardExpiry.Rule.class)
public @interface ValidCardExpiry {

	String message() default "Son kullanma tarihini AA/YY olarak yaz.";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

	@RequiredArgsConstructor
	class Rule implements ConstraintValidator<ValidCardExpiry, String> {

		private final Clock clock;

		@Override
		public boolean isValid(String value, ConstraintValidatorContext context) {
			if (value == null || !value.matches("(0[1-9]|1[0-2])/[0-9]{2}")) {
				return false;
			}
			int month = Integer.parseInt(value.substring(0, 2));
			int year = 2000 + Integer.parseInt(value.substring(3));
			YearMonth thisMonth = YearMonth.from(TurkeyTime.dateOf(clock.instant()));
			if (YearMonth.of(year, month).isBefore(thisMonth)) {
				context.disableDefaultConstraintViolation();
				context.buildConstraintViolationWithTemplate("Son kullanma tarihi geçmiş.").addConstraintViolation();
				return false;
			}
			return true;
		}

	}

}
