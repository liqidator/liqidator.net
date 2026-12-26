package net.liqidator.app.keycloak;

import java.util.List;

import org.keycloak.Config;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.Authenticator;
import org.keycloak.authentication.AuthenticatorFactory;
import org.keycloak.models.AuthenticationExecutionModel.Requirement;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.provider.ProviderConfigProperty;
import org.keycloak.sessions.AuthenticationSessionModel;

/** What Keycloak asks of every step in a flow and is the same for ours: no settings. */
abstract class StepFactory implements Authenticator, AuthenticatorFactory {

	/** The address the page was sent to, kept so that "Send again" needs no input. */
	private static final String EMAIL_NOTE = "liqidator.email";

	static void rememberEmail(AuthenticationSessionModel session, String email) {
		session.setAuthNote(EMAIL_NOTE, email);
	}

	static String rememberedEmail(AuthenticationFlowContext context) {
		return context.getAuthenticationSession().getAuthNote(EMAIL_NOTE);
	}

	/** The same page for every address. */
	static void showCheckYourEmail(AuthenticationFlowContext context) {
		context.challenge(
				context.form().setAttribute("sentTo", rememberedEmail(context)).createForm("check-your-email.ftl"));
	}

	@Override
	public Authenticator create(KeycloakSession session) {
		return this;
	}

	@Override
	public boolean requiresUser() {
		return false;
	}

	@Override
	public boolean configuredFor(KeycloakSession session, RealmModel realm, UserModel user) {
		return true;
	}

	@Override
	public void setRequiredActions(KeycloakSession session, RealmModel realm, UserModel user) {
	}

	@Override
	public String getReferenceCategory() {
		return null;
	}

	@Override
	public boolean isConfigurable() {
		return false;
	}

	@Override
	public Requirement[] getRequirementChoices() {
		return new Requirement[] { Requirement.REQUIRED };
	}

	@Override
	public boolean isUserSetupAllowed() {
		return false;
	}

	@Override
	public List<ProviderConfigProperty> getConfigProperties() {
		return List.of();
	}

	@Override
	public void init(Config.Scope config) {
	}

	@Override
	public void postInit(KeycloakSessionFactory factory) {
	}

	@Override
	public void close() {
	}

}
