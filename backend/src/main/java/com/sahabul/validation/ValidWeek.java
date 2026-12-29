package com.sahabul.validation;

import com.sahabul.dto.hours.WorkingDay;
import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Haftanın yedi gününün çalışma saatleri (FR-16). */
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ValidWeek.Rule.class)
public @interface ValidWeek {

	String message() default "Bütün günlerin saatini gir veya günü kapalı işaretle.";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

	class Rule implements ConstraintValidator<ValidWeek, List<WorkingDay>> {

		private static final Set<Integer> ALL_DAYS = Set.of(1, 2, 3, 4, 5, 6, 7);

		private static final int LAST_HOUR = 23;

		@Override
		public boolean isValid(List<WorkingDay> days, ConstraintValidatorContext context) {
			if (!hasEveryDayOnce(days)) {
				return false;
			}
			if (!days.stream().allMatch(this::hasValidHours)) {
				context.disableDefaultConstraintViolation();
				context.buildConstraintViolationWithTemplate("Açılış ve kapanış saatini seç.")
						.addConstraintViolation();
				return false;
			}
			return true;
		}

		private boolean hasEveryDayOnce(List<WorkingDay> days) {
			if (days == null || days.size() != ALL_DAYS.size()) {
				return false;
			}
			Set<Integer> dayNumbers = new HashSet<>();
			for (WorkingDay day : days) {
				if (day == null) {
					return false;
				}
				dayNumbers.add(day.dayOfWeek());
			}
			return dayNumbers.equals(ALL_DAYS);
		}

		private boolean hasValidHours(WorkingDay day) {
			if (day.openHour() == null && day.closeHour() == null) {
				return true;
			}
			return isHour(day.openHour()) && isHour(day.closeHour());
		}

		private boolean isHour(Integer hour) {
			return hour != null && hour >= 0 && hour <= LAST_HOUR;
		}

	}

}
