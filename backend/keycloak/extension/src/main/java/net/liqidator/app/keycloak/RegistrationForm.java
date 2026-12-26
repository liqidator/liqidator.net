package net.liqidator.app.keycloak;

import java.util.Locale;
import java.util.Set;

import org.keycloak.authentication.FormContext;
import org.keycloak.authentication.ValidationContext;
import org.keycloak.authentication.forms.RegistrationUserCreation;
import org.keycloak.events.Errors;
import org.keycloak.models.UserModel;
import org.keycloak.services.messages.Messages;
import org.keycloak.services.validation.Validation;
import org.keycloak.userprofile.ValidationException;

/**
 * Checks the registration form like Keycloak's own step, but treats an address that has
 * an account like any other. It creates nothing: {@link RegistrationEmail}, the next
 * step, does.
 */
public class RegistrationForm extends RegistrationUserCreation {

	private static final Set<String> EXISTS = Set.of(Messages.EMAIL_EXISTS, Messages.USERNAME_EXISTS);

	@Override
	public String getId() {
		return "liqidator-registration-form";
	}

	@Override
	public String getDisplayType() {
		return "Liqidator: check the registration form";
	}

	@Override
	public String getHelpText() {
		return "Checks the form without revealing that an email address already has an account.";
	}

	@Override
	public void validate(ValidationContext context) {
		var form = context.getHttpRequest().getDecodedFormParameters();
		try {
			getOrCreateUserProfile(context, form).validate();
		}
		catch (ValidationException e) {
			var errors = Validation.getFormErrorsFromValidation(e.getErrors())
				.stream()
				.filter(error -> !EXISTS.contains(error.getMessage()))
				.toList();
			if (!errors.isEmpty()) {
				context.error(Errors.INVALID_REGISTRATION);
				context.validationError(form, errors);
				return;
			}
		}
		context.success();
	}

	@Override
	public void success(FormContext context) {
		var email = context.getHttpRequest().getDecodedFormParameters().getFirst(UserModel.EMAIL);
		StepFactory.rememberEmail(context.getAuthenticationSession(), email.strip().toLowerCase(Locale.ROOT));
	}

}
