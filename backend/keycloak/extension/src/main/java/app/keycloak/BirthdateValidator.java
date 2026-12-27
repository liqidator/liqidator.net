package app.keycloak;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

import org.keycloak.validate.AbstractStringValidator;
import org.keycloak.validate.ValidationContext;
import org.keycloak.validate.ValidationError;
import org.keycloak.validate.ValidatorConfig;

/**
 * The check of the form for the date of birth: a date from 1900-01-01 until today. Users
 * owns the rule (BUSINESS/USERS-003) and leaves out what does not follow it; this check
 * only tells the person while they can still correct it. The copy of the date is a
 * reviewed exception: this code runs in Keycloak and cannot use ours (TECHNOLOGY-027).
 */
public class BirthdateValidator extends AbstractStringValidator {

	private static final LocalDate EARLIEST = LocalDate.of(1900, 1, 1);

	@Override
	public String getId() {
		return "app-birthdate";
	}

	@Override
	protected void doValidate(String value, String attribute, ValidationContext context, ValidatorConfig config) {
		if (!isBirthdate(value)) {
			context.addError(new ValidationError(getId(), attribute, "error-invalid-date"));
		}
	}

	private static boolean isBirthdate(String value) {
		try {
			var date = LocalDate.parse(value);
			return !date.isBefore(EARLIEST) && !date.isAfter(LocalDate.now(Clock.systemUTC()));
		}
		catch (DateTimeParseException e) {
			return false;
		}
	}

	/** A missing date is reported by the setting "required". */
	@Override
	protected boolean isIgnoreEmptyValuesConfigured(ValidatorConfig config) {
		return true;
	}

}
