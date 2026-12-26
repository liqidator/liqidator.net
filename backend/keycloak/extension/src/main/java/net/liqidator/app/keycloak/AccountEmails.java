package net.liqidator.app.keycloak;

import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.jboss.logging.Logger;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.actiontoken.DefaultActionToken;
import org.keycloak.authentication.actiontoken.resetcred.ResetCredentialsActionToken;
import org.keycloak.authentication.actiontoken.verifyemail.VerifyEmailActionToken;
import org.keycloak.authentication.requiredactions.util.EmailCooldownManager;
import org.keycloak.common.util.Time;
import org.keycloak.email.EmailException;
import org.keycloak.email.EmailTemplateProvider;
import org.keycloak.executors.ExecutorsProvider;
import org.keycloak.models.AbstractKeycloakTransaction;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.models.utils.KeycloakModelUtils;
import org.keycloak.sessions.AuthenticationSessionCompoundId;
import org.keycloak.userprofile.UserProfileContext;
import org.keycloak.userprofile.UserProfileProvider;

/**
 * Everything that depends on whether an address has an account: finding, creating or
 * changing the account and sending the email (BUSINESS/IDENTITY-005).
 *
 * <p>
 * It runs in the background, after the request is committed. The request itself does the
 * same work for every address, so neither its answer nor its duration reveals an account,
 * even if the mail server is slow. A failure is only logged, never with the address; the
 * person asks for the email again.
 */
final class AccountEmails {

	private static final Logger LOG = Logger.getLogger(AccountEmails.class);

	/** At most one email per address and kind in this time. */
	private static final int SECONDS_BETWEEN_EMAILS = 60;

	private static final String TOKEN_PLACEHOLDER = "TOKEN";

	private AccountEmails() {
	}

	/**
	 * Sends the link that verifies the address, or the notice that it has an account.
	 * @param details the submitted form, or null to send an email again
	 */
	static void sendRegistration(AuthenticationFlowContext context, String email, Map<String, List<String>> details) {
		inBackground(context, "liqidator-registration-", email, (session, request) -> {
			var realm = session.getContext().getRealm();
			var user = registeredUser(session, email, details);
			if (user == null) {
				return;
			}
			if (user.isEmailVerified() || LoginMethods.any(session, realm, user)) {
				mail(session, user).send("accountExistsSubject", "account-exists.ftl", new HashMap<>());
				return;
			}
			var seconds = realm.getActionTokenGeneratedByUserLifespan(VerifyEmailActionToken.TOKEN_TYPE);
			var token = new VerifyEmailActionToken(user.getId(), Time.currentTime() + seconds, request.authSessionId(),
					user.getEmail(), request.clientId());
			mail(session, user).sendVerifyEmail(request.link(session, token), TimeUnit.SECONDS.toMinutes(seconds));
		});
	}

	/** Sends the link with which the owner of the address chooses a new login method. */
	static void sendRecovery(AuthenticationFlowContext context, String email) {
		// A limit of its own: registering an address must not block its recovery.
		inBackground(context, "liqidator-recovery-", email, (session, request) -> {
			var realm = session.getContext().getRealm();
			var user = session.users().getUserByEmail(realm, email);
			if (user == null || !user.isEnabled()) {
				return;
			}
			var seconds = realm.getActionTokenGeneratedByUserLifespan(ResetCredentialsActionToken.TOKEN_TYPE);
			var token = new ResetCredentialsActionToken(user.getId(), user.getEmail(), Time.currentTime() + seconds,
					request.authSessionId(), request.clientId());
			mail(session, user).sendPasswordReset(request.link(session, token), TimeUnit.SECONDS.toMinutes(seconds));
		});
	}

	/**
	 * The account of the address, created or, as long as nobody has proven the address,
	 * changed to the submitted details. Null if there is none and no details were
	 * submitted.
	 */
	private static UserModel registeredUser(KeycloakSession session, String email, Map<String, List<String>> details) {
		var realm = session.getContext().getRealm();
		var user = session.users().getUserByEmail(realm, email);
		if (details == null) {
			return user;
		}
		var profiles = session.getProvider(UserProfileProvider.class);
		if (user == null) {
			user = profiles.create(UserProfileContext.REGISTRATION, details).create();
			user.setEnabled(true);
		}
		else if (!user.isEmailVerified() && !LoginMethods.any(session, realm, user)) {
			profiles.create(UserProfileContext.USER_API, details, user).update();
		}
		return user;
	}

	private static EmailTemplateProvider mail(KeycloakSession session, UserModel user) {
		return session.getProvider(EmailTemplateProvider.class).setRealm(session.getContext().getRealm()).setUser(user);
	}

	// shortcut: requests wait in memory and are lost if Keycloak stops, which costs the
	// person one more click; use a stored queue if emails go missing in practice.
	private static void inBackground(AuthenticationFlowContext context, String limitKey, String email, Job job) {
		var session = context.getSession();
		var realmId = context.getRealm().getId();
		var request = new Request(context.getAuthenticationSession().getClient().getClientId(),
				AuthenticationSessionCompoundId.fromAuthSession(context.getAuthenticationSession()).getEncodedId(),
				context.getUriInfo().getBaseUri(), context.getActionTokenUrl(TOKEN_PLACEHOLDER).toString());
		var factory = session.getKeycloakSessionFactory();
		var executor = session.getProvider(ExecutorsProvider.class).getExecutor("liqidator-account-emails");
		session.getTransactionManager().enlistAfterCompletion(new AbstractKeycloakTransaction() {
			@Override
			protected void commitImpl() {
				executor.execute(() -> run(() -> KeycloakModelUtils.runJobInTransaction(factory, background -> {
					var realm = background.realms().getRealm(realmId);
					background.getContext().setRealm(realm);
					background.getContext().setClient(realm.getClientByClientId(request.clientId()));
					if (background.singleUseObjects()
						.putIfAbsent(EmailCooldownManager.getHashedCacheKey(limitKey, email), SECONDS_BETWEEN_EMAILS)) {
						job.run(background, request);
					}
				})));
			}

			@Override
			protected void rollbackImpl() {
				// Nothing was promised to the person, so nothing is sent.
			}
		});
	}

	private static void run(Runnable job) {
		try {
			job.run();
		}
		catch (RuntimeException e) {
			// Only the types: the messages can contain the address.
			LOG.errorf("An account email was not sent: %s", describe(e));
		}
	}

	private static String describe(Throwable failure) {
		var types = new StringBuilder(failure.getClass().getSimpleName());
		for (var cause = failure.getCause(); cause != null; cause = cause.getCause()) {
			types.append(" <- ").append(cause.getClass().getSimpleName());
		}
		return types.toString();
	}

	/** What the background job needs from the request, which has ended by then. */
	private record Request(String clientId, String authSessionId, URI baseUri, String linkTemplate) {

		String link(KeycloakSession session, DefaultActionToken token) {
			RealmModel realm = session.getContext().getRealm();
			return linkTemplate.replace("key=" + TOKEN_PLACEHOLDER, "key=" + token.serialize(session, realm, baseUri));
		}

	}

	private interface Job {

		void send(KeycloakSession session, Request request) throws EmailException;

		default void run(KeycloakSession session, Request request) {
			try {
				send(session, request);
			}
			catch (EmailException e) {
				throw new IllegalStateException(e);
			}
		}

	}

}
