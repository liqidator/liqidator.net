package net.liqidator.app.keycloak;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.models.UserModel;

/**
 * Follows {@link RegistrationForm}: asks for the email and shows "check your email". The
 * flow ends here. The account is never attached to this browser; only the link in the
 * email continues.
 */
public class RegistrationEmail extends StepFactory {

	@Override
	public String getId() {
		return "liqidator-registration-email";
	}

	@Override
	public String getDisplayType() {
		return "Liqidator: send the registration email";
	}

	@Override
	public String getHelpText() {
		return "Creates the account, sends the link and shows the same page for every address. Must follow the form.";
	}

	@Override
	public void postInit(KeycloakSessionFactory factory) {
		LogWithoutAddresses.install();
	}

	/** Runs in the request of the form, and again if the person reloads the page. */
	@Override
	public void authenticate(AuthenticationFlowContext context) {
		var form = context.getHttpRequest().getDecodedFormParameters();
		if (form.containsKey(UserModel.EMAIL)) {
			Map<String, List<String>> details = new HashMap<>(form);
			details.put(UserModel.EMAIL, List.of(rememberedEmail(context)));
			AccountEmails.sendRegistration(context, rememberedEmail(context), details);
		}
		showCheckYourEmail(context);
	}

	@Override
	public void action(AuthenticationFlowContext context) {
		AccountEmails.sendRegistration(context, rememberedEmail(context), null);
		showCheckYourEmail(context);
	}

}
