package app.keycloak;

import java.util.Locale;

import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.AuthenticationFlowError;
import org.keycloak.authentication.actiontoken.resetcred.ResetCredentialsActionToken;
import org.keycloak.models.DefaultActionTokenKey;
import org.keycloak.models.utils.FormMessage;
import org.keycloak.services.managers.AuthenticationManager;
import org.keycloak.sessions.AuthenticationSessionModel;

/**
 * The whole recovery flow. It asks for the address, answers every address the same way,
 * and, once the link in the email is opened, lets the person choose a new login method
 * with {@link ChooseLoginMethods}. It never forces a password on anyone.
 */
public class Recovery extends StepFactory {

	/** A copy of the limit in Users (BUSINESS/USERS-003), see TECHNOLOGY-027. */
	private static final int MAX_EMAIL_LENGTH = 254;

	@Override
	public String getId() {
		return "app-recovery";
	}

	@Override
	public String getDisplayType() {
		return "App: recovery";
	}

	@Override
	public String getHelpText() {
		return "Sends a link and then lets the person choose a new password or passkey. Must be the only step.";
	}

	@Override
	public void authenticate(AuthenticationFlowContext context) {
		var userId = userOfRecoveryLink(context.getAuthenticationSession());
		if (userId == null) {
			context.challenge(context.form().createPasswordReset());
			return;
		}
		var user = context.getSession().users().getUserById(context.getRealm(), userId);
		context.setUser(user);
		user.setEmailVerified(true); // the link was sent to this address
		ChooseLoginMethods.startRecovery(context);
		context.success();
	}

	/**
	 * The account whose recovery link was opened, or null. Keycloak notes the account for
	 * every kind of link, and a verification link stays valid after its use, so the kind
	 * must be checked: only a recovery link may replace the login methods.
	 */
	private static String userOfRecoveryLink(AuthenticationSessionModel session) {
		var note = session.getAuthNote(AuthenticationManager.INVALIDATE_ACTION_TOKEN);
		var link = (note != null) ? DefaultActionTokenKey.from(note) : null;
		if (link == null || !ResetCredentialsActionToken.TOKEN_TYPE.equals(link.getActionId())) {
			return null;
		}
		var userId = session.getAuthNote(DefaultActionTokenKey.ACTION_TOKEN_USER_ID);
		return link.getUserId().equals(userId) ? userId : null;
	}

	@Override
	public void action(AuthenticationFlowContext context) {
		var form = context.getHttpRequest().getDecodedFormParameters();
		if (form.containsKey("username")) {
			var email = form.getFirst("username").strip().toLowerCase(Locale.ROOT);
			if (email.isEmpty() || email.length() > MAX_EMAIL_LENGTH) {
				context.failureChallenge(AuthenticationFlowError.INVALID_USER,
						context.form()
							.addError(new FormMessage("username", "missingUsernameMessage"))
							.createPasswordReset());
				return;
			}
			rememberEmail(context.getAuthenticationSession(), email);
		}
		if (rememberedEmail(context) == null) {
			context.challenge(context.form().createPasswordReset());
			return;
		}
		AccountEmails.sendRecovery(context, rememberedEmail(context));
		showCheckYourEmail(context);
	}

}
