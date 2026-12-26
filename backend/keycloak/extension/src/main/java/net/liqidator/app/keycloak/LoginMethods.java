package net.liqidator.app.keycloak;

import java.util.List;

import org.keycloak.credential.CredentialModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.models.credential.PasswordCredentialModel;
import org.keycloak.models.credential.WebAuthnCredentialModel;

/**
 * With what an account can log in: a password, passkeys or an external login. A finished
 * account always has at least one (BUSINESS/IDENTITY-005).
 */
final class LoginMethods {

	private LoginMethods() {
	}

	static boolean any(KeycloakSession session, RealmModel realm, UserModel user) {
		return hasPassword(user) || !passkeys(user).isEmpty() || hasExternalLogin(session, realm, user);
	}

	static boolean onlyOnePasskey(KeycloakSession session, RealmModel realm, UserModel user) {
		return passkeys(user).size() < 2 && !hasPassword(user) && !hasExternalLogin(session, realm, user);
	}

	static boolean hasPassword(UserModel user) {
		return user.credentialManager().isConfiguredFor(PasswordCredentialModel.TYPE);
	}

	static List<CredentialModel> passkeys(UserModel user) {
		return user.credentialManager()
			.getStoredCredentialsByTypeStream(WebAuthnCredentialModel.TYPE_PASSWORDLESS)
			.toList();
	}

	static void removePassword(UserModel user) {
		var passwords = user.credentialManager()
			.getStoredCredentialsByTypeStream(PasswordCredentialModel.TYPE)
			.map(CredentialModel::getId)
			.toList();
		passwords.forEach(user.credentialManager()::removeStoredCredentialById);
	}

	private static boolean hasExternalLogin(KeycloakSession session, RealmModel realm, UserModel user) {
		return session.users().getFederatedIdentitiesStream(realm, user).findAny().isPresent();
	}

}
