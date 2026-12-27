package app.keycloak;

import com.webauthn4j.converter.util.ObjectConverter;
import org.keycloak.authentication.authenticators.browser.WebAuthnMetadataService;
import org.keycloak.credential.CredentialProvider;
import org.keycloak.credential.CredentialTypeMetadata;
import org.keycloak.credential.CredentialTypeMetadataContext;
import org.keycloak.credential.WebAuthnPasswordlessCredentialProvider;
import org.keycloak.credential.WebAuthnPasswordlessCredentialProviderFactory;
import org.keycloak.models.KeycloakSession;

/**
 * Keycloak's passkeys, except that the last login method of an account is reported as not
 * removable (BUSINESS/IDENTITY-005). Keycloak then refuses to delete it everywhere.
 * Passwords need no such guard: Keycloak never lets a person remove one.
 */
// shortcut: two passkeys deleted at the same moment can still leave none; the next login
// needs a recovery then. Lock the account while deleting if that ever happens.
public class LastPasskeyGuard extends WebAuthnPasswordlessCredentialProviderFactory {

	/** Above Keycloak's own provider, which has the same id. */
	private static final int ORDER = 100;

	@Override
	public int order() {
		return ORDER;
	}

	@Override
	public CredentialProvider create(KeycloakSession session) {
		return new Provider(session, getMetadataService(), createOrGetObjectConverter());
	}

	private static final class Provider extends WebAuthnPasswordlessCredentialProvider {

		private Provider(KeycloakSession session, WebAuthnMetadataService metadata, ObjectConverter converter) {
			super(session, metadata, converter);
		}

		@Override
		public CredentialTypeMetadata getCredentialTypeMetadata(CredentialTypeMetadataContext context) {
			var type = super.getCredentialTypeMetadata(context);
			var session = getKeycloakSession();
			if (context.getUser() == null
					|| !LoginMethods.onlyOnePasskey(session, session.getContext().getRealm(), context.getUser())) {
				return type;
			}
			return CredentialTypeMetadata.builder()
				.type(type.getType())
				.category(type.getCategory())
				.displayName(type.getDisplayName())
				.helpText(type.getHelpText())
				.iconCssClass(type.getIconCssClass())
				.createAction(type.getCreateAction())
				.removeable(false)
				.build(session);
		}

	}

}
