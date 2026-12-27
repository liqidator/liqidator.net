package app.keycloak;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.keycloak.Config;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.InitiatedActionSupport;
import org.keycloak.authentication.RequiredActionContext;
import org.keycloak.authentication.RequiredActionFactory;
import org.keycloak.authentication.RequiredActionProvider;
import org.keycloak.authentication.requiredactions.WebAuthnPasswordlessRegisterFactory;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.MultivaluedMap;
import org.keycloak.common.util.Time;
import org.keycloak.credential.CredentialModel;
import org.keycloak.models.DefaultActionTokenKey;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.models.UserModel;
import org.keycloak.models.UserModel.RequiredAction;
import org.keycloak.models.utils.FormMessage;
import org.keycloak.authentication.AuthenticatorUtil;
import org.keycloak.services.managers.AuthenticationManager;
import org.keycloak.services.validation.Validation;
import org.keycloak.userprofile.UserProfileContext;
import org.keycloak.userprofile.UserProfileProvider;
import org.keycloak.userprofile.ValidationException;

/**
 * Finishes a registration and a recovery (BUSINESS/IDENTITY-005): the person confirms
 * their details, then creates passkeys, sets a password, or both.
 *
 * <p>
 * It is required whenever a verified account has no login method, and after a recovery
 * link. It cannot be started from a login link ({@code kc_action}), because that would
 * reopen the editing of the profile.
 *
 * <p>
 * Passkeys and passwords are handled by Keycloak's own steps, which run inside this one,
 * so a person can always go back and choose something else.
 */
public class ChooseLoginMethods implements RequiredActionProvider, RequiredActionFactory {

	static final String ID = "app-login-methods";

	/** Which page is open: the details, or one of Keycloak's steps. Empty: the choice. */
	private static final String STEP = "app.step";

	private static final String DETAILS = "details";

	private static final String DETAILS_CONFIRMED = "app.details-confirmed";

	/** Only in a recovery: the ids of the passkeys the account had before. */
	private static final String OLD_PASSKEYS = "app.old-passkeys";

	private static final String NEW_PASSWORD = "app.new-password";

	/** Attribute of {@code footer.ftl}. */
	private static final String BACK_BUTTON = "chooseAnotherWay";

	/** Keeps a used link blocked a little longer than it is valid on any server. */
	private static final int CLOCK_DIFFERENCE_SECONDS = 60;

	static void startRecovery(AuthenticationFlowContext context) {
		var session = context.getAuthenticationSession();
		var ids = LoginMethods.passkeys(context.getUser())
			.stream()
			.map(CredentialModel::getId)
			.collect(Collectors.joining(","));
		session.setAuthNote(OLD_PASSKEYS, ids);
		if (LoginMethods.any(context.getSession(), context.getRealm(), context.getUser())) {
			session.setAuthNote(DETAILS_CONFIRMED, "true"); // a finished account
		}
		session.addRequiredAction(ID);
	}

	@Override
	public InitiatedActionSupport initiatedActionSupport() {
		return InitiatedActionSupport.NOT_SUPPORTED;
	}

	@Override
	public void evaluateTriggers(RequiredActionContext context) {
		var user = context.getUser();
		if (user != null && user.isEmailVerified()
				&& !LoginMethods.any(context.getSession(), context.getRealm(), user)) {
			context.getAuthenticationSession().addRequiredAction(ID);
		}
	}

	@Override
	public void requiredActionChallenge(RequiredActionContext context) {
		if (detailsMissing(context)) {
			setNote(context, STEP, DETAILS);
			showDetails(context, null, List.of());
		}
		else {
			showChoice(context);
		}
	}

	@Override
	public void processAction(RequiredActionContext context) {
		var form = context.getHttpRequest().getDecodedFormParameters();
		var step = note(context, STEP);
		if (detailsMissing(context)) {
			confirmDetails(context);
		}
		else if (step == null || DETAILS.equals(step)) {
			choose(context, form.getFirst("choice"), form.getFirst("remove"));
		}
		else if (form.containsKey("back")) {
			showChoice(context);
		}
		else {
			continueStep(context, step);
		}
	}

	private static boolean detailsMissing(RequiredActionContext context) {
		return note(context, DETAILS_CONFIRMED) == null;
	}

	/**
	 * Whoever filled in the form had not yet proven the address, so the owner decides
	 * here. The address itself cannot be changed.
	 */
	private void confirmDetails(RequiredActionContext context) {
		var user = context.getUser();
		var form = new MultivaluedHashMap<String, String>(context.getHttpRequest().getDecodedFormParameters());
		form.putSingle(UserModel.EMAIL, user.getEmail());
		form.putSingle(UserModel.USERNAME, user.getUsername());
		try {
			context.getSession()
				.getProvider(UserProfileProvider.class)
				.create(UserProfileContext.UPDATE_PROFILE, form, user)
				.update(false);
		}
		catch (ValidationException e) {
			showDetails(context, form, Validation.getFormErrorsFromValidation(e.getErrors()));
			return;
		}
		setNote(context, DETAILS_CONFIRMED, "true");
		showChoice(context);
	}

	private static void showDetails(RequiredActionContext context, MultivaluedMap<String, String> form,
			List<FormMessage> errors) {
		var page = context.form().setUser(context.getUser()).setAttribute("address", context.getUser().getEmail());
		if (form != null) {
			page.setFormData(form).setErrors(errors);
		}
		context.challenge(page.createResponse(RequiredAction.UPDATE_PROFILE));
	}

	private void choose(RequiredActionContext context, String choice, String remove) {
		if (remove != null) {
			// Not before there is a new method: the last one must stay (IDENTITY-005).
			if (canFinish(context) && oldPasskeys(context).contains(remove)) {
				context.getUser().credentialManager().removeStoredCredentialById(remove);
			}
			showChoice(context);
		}
		else if ("finish".equals(choice) && canFinish(context)) {
			context.success();
		}
		else if ("passkey".equals(choice)) {
			startStep(context, WebAuthnPasswordlessRegisterFactory.PROVIDER_ID);
		}
		else if ("password".equals(choice)) {
			startStep(context, RequiredAction.UPDATE_PASSWORD.name());
		}
		else {
			showChoice(context);
		}
	}

	private static void startStep(RequiredActionContext context, String step) {
		setNote(context, STEP, step);
		showBackButton(context);
		keycloakStep(context, step).requiredActionChallenge(context);
	}

	private static void continueStep(RequiredActionContext context, String step) {
		showBackButton(context);
		keycloakStep(context, step).processAction(context);
		if (context.getStatus() != RequiredActionContext.Status.SUCCESS) {
			return;
		}
		if (RequiredAction.UPDATE_PASSWORD.name().equals(step)) {
			setNote(context, NEW_PASSWORD, "true");
		}
		if (isRecovery(context)) {
			// At once, not at "Finish": a person who leaves now must be safe as well.
			if (note(context, NEW_PASSWORD) == null) {
				LoginMethods.removePassword(context.getUser());
			}
			// Also ends a recovery that is still open in another browser.
			AuthenticatorUtil.logoutOtherSessions(context);
			endRecoveryLink(context);
		}
		showChoice(context);
	}

	/** Keycloak would do it only at "Finish", but the link must work only once. */
	private static void endRecoveryLink(RequiredActionContext context) {
		var session = context.getAuthenticationSession();
		var link = session.getAuthNote(AuthenticationManager.INVALIDATE_ACTION_TOKEN);
		if (link != null) {
			var secondsLeft = DefaultActionTokenKey.from(link).getExp() - Time.currentTime();
			context.getSession().revokedTokens().put(link, Math.max(1, secondsLeft + CLOCK_DIFFERENCE_SECONDS));
			session.removeAuthNote(AuthenticationManager.INVALIDATE_ACTION_TOKEN);
		}
	}

	private static RequiredActionProvider keycloakStep(RequiredActionContext context, String step) {
		return context.getSession().getProvider(RequiredActionProvider.class, step);
	}

	/** Read by {@code footer.ftl}, so that Keycloak's own pages need no copy. */
	private static void showBackButton(RequiredActionContext context) {
		context.form().setAttribute(BACK_BUTTON, true);
	}

	private static void showChoice(RequiredActionContext context) {
		context.getAuthenticationSession().removeAuthNote(STEP);
		var old = oldPasskeys(context);
		var passkeys = LoginMethods.passkeys(context.getUser())
			.stream()
			.map(passkey -> new Passkey(passkey.getId(), passkey.getUserLabel(), old.contains(passkey.getId())))
			.toList();
		context.challenge(context.form()
			.setAttribute(BACK_BUTTON, false)
			.setAttribute("passkeys", passkeys)
			.setAttribute("hasPassword", LoginMethods.hasPassword(context.getUser()))
			.setAttribute("recovery", isRecovery(context))
			.setAttribute("canFinish", canFinish(context))
			.createForm("login-methods.ftl"));
	}

	/** After a recovery only a new method counts: the old ones may be lost or stolen. */
	private static boolean canFinish(RequiredActionContext context) {
		if (!isRecovery(context)) {
			return LoginMethods.any(context.getSession(), context.getRealm(), context.getUser());
		}
		var old = oldPasskeys(context);
		return note(context, NEW_PASSWORD) != null || LoginMethods.passkeys(context.getUser())
			.stream()
			.anyMatch(passkey -> !old.contains(passkey.getId()));
	}

	private static boolean isRecovery(RequiredActionContext context) {
		return note(context, OLD_PASSKEYS) != null;
	}

	private static List<String> oldPasskeys(RequiredActionContext context) {
		return isRecovery(context) ? Arrays.asList(note(context, OLD_PASSKEYS).split(",")) : List.of();
	}

	private static String note(RequiredActionContext context, String name) {
		return context.getAuthenticationSession().getAuthNote(name);
	}

	private static void setNote(RequiredActionContext context, String name, String value) {
		context.getAuthenticationSession().setAuthNote(name, value);
	}

	@Override
	public String getId() {
		return ID;
	}

	@Override
	public String getDisplayText() {
		return "App: choose login methods";
	}

	@Override
	public RequiredActionProvider create(KeycloakSession session) {
		return this;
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

	/**
	 * A passkey on the page.
	 *
	 * @param old whether the account had it before the recovery, so it can be removed
	 */
	public record Passkey(String id, String name, boolean old) {
	}

}
